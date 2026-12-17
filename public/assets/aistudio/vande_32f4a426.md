# Vấn đề dự án NexoTTS — Phần C++, Model hỗ trợ / không hỗ trợ, Đề xuất model

> Phạm vi rà soát: `core/native-tts` (C++/JNI/CMake), `core/data` (ModelCatalog, ModelRepository, ModelDownloadWorker), `core/model` (policy, TextChunker).
> Thiết bị mốc theo spec: Motorola Edge 2021 (Snapdragon 778G, Adreno 642L, `arm64-v8a`).
> Chú thích độ chắc chắn: **[Đã xác minh]** = đối chiếu trực tiếp với code hoặc tài liệu upstream; **[Cần kiểm tra]** = suy luận hợp lý nhưng chưa thử build/chạy.

---

## 1. Tóm tắt nhanh

| Mục | Kết luận |
| :-- | :-- |
| Engine thực sự tạo ra âm thanh | Chỉ **Piper (VITS)** và **Kokoro** qua sherpa-onnx, và cả hai đều đang có lỗi cấu hình (xem §3) |
| VieNeu v3 Turbo | **Chưa hoạt động**: C++ chỉ tokenize + decode prompt rồi trả lỗi, không sinh ra một mẫu âm thanh nào |
| VieNeu v3 Nano | **Chưa hoạt động**: engine chỉ gán `initialized_ = true`, không nạp model nào |
| Voice cloning | **Không có thật**: `reference_audio_path` được nhận nhưng không dùng ở đâu |
| Tăng tốc GPU (Vulkan) | Chỉ áp dụng cho Turbo vốn chưa chạy; với Piper/Kokoro nhánh GPU lại chuyển sang NNAPI (không liên quan Vulkan) |
| Rủi ro build | Phụ thuộc tải mạng lúc configure, nhiều tệp tải về không có hash, sherpa-onnx v1.10.42 quá cũ cho Kokoro v1.0 |

Ưu tiên sửa: **P0** (app không chạy được tính năng quảng cáo) → **P1** (chạy được nhưng sai/chậm/dễ crash) → **P2** (chất lượng, bảo trì).

---

## 2. Vấn đề phần C++

### P0 — Chặn tính năng

**2.1. VieNeu Turbo không bao giờ sinh âm thanh** — `vieneu_engine.cpp:117-175`
- Luồng hiện tại: tokenize văn bản → tạo `llama_context` → `llama_decode` đúng **một lần** trên prompt → dừng và trả `"VieNeu codec graph execution requires packaged ONNX acoustic tokenizer weights."`
- Thiếu hoàn toàn: vòng lặp sinh token (sampling), ánh xạ token → mã codec, chạy codec ONNX để ra PCM 48 kHz, gọi `onChunk`.
- `codec.onnx` được truyền xuống C++ nhưng **không có ONNX Runtime nào được gọi trong `vieneu_engine.cpp`** (chỉ `llama.h`).
- Hậu quả: người dùng tải ~245 MB, chọn Turbo, bấm đọc → luôn lỗi. Với policy `AUTO` Turbo còn được ưu tiên GPU, thất bại rồi retry CPU, thất bại lần nữa.

**2.2. VieNeu Nano là stub rỗng** — `vieneu_engine.cpp:62-70, 175-178`
- Constructor chỉ đặt `backend_name_` và `initialized_ = true`, không đọc `model.onnx`. `synthesize()` luôn trả `"...requires downloaded model bundle."`.
- Nút "Nano" trong catalog (~280 MB) hiện tại là tải về để không dùng được.

**2.3. Voice cloning không tồn tại** — `nexo_tts_jni.cpp:230`, `vieneu_engine.cpp`
- `req.reference_audio_path` được gán rồi không engine nào đọc. Catalog lại đặt `supportsVoiceCloning = true` cho Turbo và UI (`StudioScreen.kt:378`) hiển thị mục chọn mẫu giọng.
- Nên ẩn tính năng cho tới khi có encoder tham chiếu thật.

**2.4. Prompt cho Turbo sai định dạng** — `vieneu_engine.cpp:117-135`
- `llama_tokenize` được gọi trực tiếp trên văn bản thô với `add_special=true, parse_special=true`. VieNeu v3 dùng phonemizer riêng (sea-g2p theo tài liệu upstream) và định dạng prompt có token giọng/cảm xúc; văn bản thô sẽ cho kết quả sai kể cả khi vòng sinh được viết thêm.

### P1 — Dễ lỗi / sai hành vi

**2.5. `nativeReleaseModel` đặt cờ hủy sau khi lấy mutex** — `nexo_tts_jni.cpp:271-272`
- `lock_guard` đứng trước `g_cancel_requested.store(true)`. Khi đang synthesize (giữ mutex suốt quá trình) thì hàm release phải chờ synthesize xong mới được đặt cờ → cờ hủy vô tác dụng, UI treo khi đổi model/thoát.
- Sửa: đặt cờ **trước** khi lock.

**2.6. Cờ hủy bị reset mất ở đầu synthesize** — `nexo_tts_jni.cpp:233`
- `g_cancel_requested.store(false)` ngay đầu `nativeSynthesizeChunk` làm mất yêu cầu hủy đến trong khoảng giữa lệnh Kotlin và lúc vào native. Nên dùng cơ chế "generation id" hoặc reset khi bắt đầu một *phiên* (không phải mỗi chunk).

**2.7. Ngoại lệ C++ trong synthesize không được bắt** — `nexo_tts_jni.cpp:236-251`
- `nativeInitModel` có `try/catch`, nhưng `nativeSynthesizeChunk` gọi `g_active_engine->synthesize(...)` **không có try/catch**. Ngoại lệ (`std::bad_alloc`, lỗi từ llama/sherpa) xuyên qua JNI → `std::terminate` → app crash.

**2.8. Hardware probe chọn nhầm nhân** — `hardware_probe.cpp:50`
- Ngưỡng `0.78 × max_freq`: Snapdragon 778G có 1×A78 @2.4 GHz, 3×A78 @2.2 GHz, 4×A55 @1.9 GHz. Ngưỡng ≈ 1.87 GHz → **4 nhân A55 (1.9 GHz) cũng bị tính là "big"** → 8 nhân, bị kẹp ở 6 (`:60`). Comment trong code ghi "4 threads trên SD778G" nhưng thực tế sẽ ra 6 luồng chạy lẫn nhân little, thường chậm hơn 4 luồng.
- Cách tốt hơn: nhóm theo cluster (khoảng cách tần số lớn nhất) hoặc đọc `cpu_capacity`. **[Cần kiểm tra]** thông số nhân theo tài liệu SoC; nên log thực tế trên máy.
- Ngoài ra đọc `/sys/devices/system/cpu/*/cpufreq` có thể bị SELinux chặn trên một số máy Android mới, khi đó rơi về `total/2`.

**2.9. Probe GPU khởi tạo luôn backend ggml-vulkan** — `hardware_probe.cpp:96-112`
- Mỗi lần probe gọi `ensureLlamaBackendInitialized()` + liệt kê thiết bị ggml → nạp driver Vulkan của Adreno ngay lúc khởi động hoặc mở Settings, kể cả khi người dùng không dùng Turbo.
- Crash trong driver là **tín hiệu native (SIGSEGV)**, `try/catch (...)` không bắt được. Nên dùng probe nhẹ (chỉ `dlopen` + `vkEnumerateInstanceVersion`) và chỉ khởi tạo ggml khi thật sự nạp model GPU.

**2.10. "GPU" của Piper/Kokoro thực chất là NNAPI** — `sherpa_engine.cpp:45`, `HardwareAndUpdateModels.kt:34`
- `provider = use_gpu ? "nnapi" : "cpu"`. Khi người dùng chọn `GPU` (hoặc policy bật), Piper/Kokoro chạy NNAPI chứ không phải Vulkan. Bản ONNX Runtime static v1.17.1 dùng ở đây **[Cần kiểm tra]** có được build kèm NNAPI EP hay không; NNAPI cũng thường chậm hơn hoặc lỗi op với VITS/StyleTTS2.
- Nên khóa Piper/Kokoro ở CPU, bỏ lựa chọn GPU cho hai engine này.
- Nhãn `"sherpa-onnx (CPU XNNPACK)"` (`:61`) không chính xác: provider `cpu` của sherpa là CPU EP mặc định, không phải XNNPACK.

**2.11. `noise_scale` từ UI bị bỏ qua** — `sherpa_engine.cpp:31-33`
- Tham số cố định `0.667 / 0.8 / 1.0` tại thời điểm tạo engine; `SynthesisRequest.noise_scale` không được dùng. Slider "noise" ở Studio (`supportsNoiseControl = true`) không có tác dụng. Với sherpa C API các tham số này là cấu hình lúc tạo model, nên muốn đổi theo request phải tạo lại engine (hoặc bỏ slider).

**2.12. `debug = 1` trong bản release** — `sherpa_engine.cpp:44`
- Ghi log dài mỗi lần khởi tạo/suy luận, tốn thời gian và làm lộ đường dẫn vào logcat. Nên gắn với `BuildConfig.DEBUG`.

**2.13. Tạo `llama_context` mới cho mỗi chunk** — `vieneu_engine.cpp:134-148`
- Mỗi lần gọi synthesize cấp phát context 1024 token rồi giải phóng. Với văn bản dài (nhiều chunk ~220 ký tự) đây là chi phí lớn trên mobile. Khi viết vòng sinh thật, cần giữ context + KV cache giữa các chunk của cùng phiên.

**2.14. Khóa cache model thiếu trường** — `nexo_tts_jni.cpp:138-146`
- Cache hit chỉ so kind, GPU, đường dẫn/inode/size/mtime của file model chính. Đổi `numThreads`, `voices.bin`, `tokens`, `lexicon`, `espeak-ng-data` hoặc file codec không kích hoạt nạp lại.

### P2 — Build, hiệu năng, pháp lý

**2.15. sherpa-onnx v1.10.42 quá cũ cho cấu hình hiện tại** — `CMakeLists.txt:154`
- **[Đã xác minh]** Hỗ trợ Kokoro v1.0 đa ngôn ngữ (có `lexicon`) chỉ xuất hiện từ **v1.10.43**, và lỗi lexicon của Kokoro được sửa ở **v1.10.46**. Code gán `ttsCfg.model.kokoro.lexicon` (`sherpa_engine.cpp:39`) có thể không biên dịch hoặc không chạy được với v1.10.42.
- Nên nâng lên bản ổn định mới (≥ 1.11.x) và build lại.
- Lưu ý khi nâng cấp: cấu hình đang `memset(0)`; các bản mới có thêm `silence_scale` (điều chỉnh độ dài khoảng lặng). Nếu để 0 thì khoảng ngắt câu có thể bị triệt tiêu → phải đặt mặc định tường minh sau khi nâng.

**2.16. Tải phụ thuộc lúc configure, nhiều mục không có hash** — `CMakeLists.txt:76-154`
- Có hash: Vulkan-Headers, SPIRV-Headers, llama.cpp, Eigen. **Không có hash**: ONNX Runtime static (zip từ GitHub), sherpa-onnx (tarball tag). Build không tái lập được và có rủi ro chuỗi cung ứng. Nên thêm `URL_HASH` hoặc vendoring.
- Build offline/CI bị chặn mạng sẽ thất bại ngay ở bước configure; `find_program(glslc ... REQUIRED)` cũng làm hỏng build ở máy dev chưa có NDK shader-tools.
- Patch `ggml-vulkan.cpp` bằng `string(REPLACE ...)` (`:86-92`) rất giòn: đổi revision llama.cpp là có thể mất tác dụng mà không báo lỗi.
- x86_64 cũng build toàn bộ llama + Vulkan + sherpa → build rất lâu; nên mặc định chỉ build `arm64-v8a` và để x86_64 là tùy chọn cho emulator.

**2.17. Biên dịch CPU chưa tối ưu cho ARM** — `CMakeLists.txt:40-51`
- `GGML_NATIVE=OFF`, `GGML_CPU_ALL_VARIANTS=OFF` và không đặt `GGML_CPU_ARM_ARCH`; `GGML_CPU_KLEIDIAI=ON` nhưng không có cờ kiến trúc tương ứng nên các kernel dotprod/i8mm có thể không được bật. Cortex-A78 có dotprod/fp16 (không có i8mm). **[Cần kiểm tra]** Nên thử `-DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16` và đo tốc độ.

**

## 3. Model: hỗ trợ và không hỗ trợ

### 3.1. Bảng trạng thái từng model trong `ModelCatalog.kt`

| Model | Engine | Trạng thái thực tế | Lý do chính |
| :-- | :-- | :-- | :-- |
| Piper Vietnamese (vais1000 medium) | sherpa VITS | **Hỗ trợ có điều kiện** | Chạy được nếu có `tokens.txt` + metadata sherpa + `espeak-ng-data`. Gói tải hiện tại **không** đủ điều kiện (xem 3.2) |
| Piper English US (lessac medium) | sherpa VITS | **Hỗ trợ có điều kiện** | Cùng vấn đề như trên |
| Kokoro v1.0 multi-speaker | sherpa Kokoro | **Không chạy được hiện tại** | Sai nguồn file, sai bộ file, sherpa quá cũ (3.3) |
| VieNeu-TTS v3 Nano | ONNX (tự viết) | **Không hỗ trợ (stub)** | Không có runtime; kiến trúc nhiều graph, không phải một `model.onnx` |
| VieNeu-TTS v3 Turbo (GGUF + Vulkan) | llama.cpp + codec ONNX | **Không hỗ trợ (stub)** | Thiếu vòng sinh, codec, phonemizer; nguồn GGUF chưa xác minh |
| Online (OpenAI / Google Cloud) | HTTP | Ngoài phạm vi C++ | Không rà soát ở đây |

### 3.2. Lỗi cấu hình khiến Piper không chạy

1. **Dùng `.onnx.json` làm `tokens`** — `ModelRepository.kt:66-67`: nếu không có `tokens.txt`, code lấy file `*.onnx.json`. sherpa-onnx cần `tokens.txt` dạng danh sách ký hiệu, không phải JSON cấu hình của Piper → khởi tạo thất bại.
2. **Model Piper gốc (rhasspy) chưa có metadata sherpa** — cần bản đã chuyển đổi (có `tokens.txt` và metadata nhúng) như các gói `vits-piper-*` của k2-fsa. Tải thẳng `.onnx` từ `rhasspy/piper-voices` (`ModelCatalog.kt`) không đủ. **[Cần kiểm tra]** bằng cách chạy thử khởi tạo thực tế.
3. **`espeak-ng-data` tải từ nhánh `master` của một repo GitHub cá nhân, không ghim phiên bản, không kiểm checksum** (`ModelDownloadWorker.kt:114`), lỗi bị nuốt bằng `runCatching` (`:28`) → model hiển thị "đã cài" nhưng chạy lỗi vì thiếu dữ liệu. Ngoài ra giải nén zip **không kiểm tra đường dẫn canonical** (Zip Slip) tại `:132-137`. Nên đóng gói `espeak-ng-data` cùng model (hoặc trong assets) và kiểm `canonicalPath`.
4. `resolvePaths` chọn "file `.onnx` đầu tiên" bằng `listFiles().firstOrNull` (`:62-64`): thứ tự không xác định, gây chọn nhầm khi thư mục có nhiều `.onnx` (Nano/Turbo).

### 3.3. Lỗi cấu hình khiến Kokoro không chạy

- **[Đã xác minh]** Bộ file sherpa-onnx cần cho `kokoro-multi-lang-v1_0` là: `model.onnx`, `voices.bin`, `tokens.txt`, `lexicon-us-en.txt` (+ `lexicon-zh.txt` nếu dùng tiếng Trung), `espeak-ng-data/`, và `dict/` cho tiếng Trung — phát hành chính thức tại `github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models`.
- Catalog đặt `id = kokoro-multi-lang-v1_0` nhưng tải file từ `onnx-community/Kokoro-82M-v1.0-ONNX` (`model_quantized.onnx`, `tokens.txt`, `voices.bin`). Đây là bản xuất ONNX cho thư viện khác: **[Cần kiểm tra]** nhiều khả năng không có sẵn `tokens.txt`/`voices.bin` ở đường dẫn đó và mô hình chưa có metadata sherpa (một nguồn cộng đồng cũng ghi rõ phải vá metadata sherpa lên bản xuất của kokoro-onnx mới dùng được).
- `resolvePaths` chỉ lấy **một** file `lexicon*.txt` (`:68`) trong khi sherpa nhận danh sách phân cách bằng dấu phẩy.
- `isModelInstalled` chỉ kiểm tra file đầu tiên trong danh sách (`:55`) → thiếu `tokens`/`voices` vẫn báo "đã cài".
- Kokoro không hỗ trợ tiếng Việt; chỉ nên dùng cho tiếng Anh (và tiếng Trung nếu đóng gói đủ).

### 3.4. Vì sao VieNeu v3 chưa thể "cắm vào" như hai engine kia

Theo tài liệu upstream (README/model card của VieNeu-TTS v3 Turbo):
- Turbo = backbone kiểu Qwen (~0.1B) + codec **MOSS-Audio-Tokenizer-Nano** 48 kHz, dùng phonemizer **sea-g2p**; phân phối chính thức là safetensors + các bản xuất **ONNX** (đường CPU của họ chạy ONNX Runtime). README ghi RTF ≈ 0.5 trên Core i5 đời 12 — tức **chưa thể giả định real-time trên SD778G**.
- Nano = kiến trúc non-autoregressive nhiều thành phần (text encoder, duration predictor, estimator flow-matching, codec decoder). Không phải một file `model.onnx` duy nhất như catalog đang giả định.
- **Các URL catalog trỏ tới `pnnbao-ump/VieNeu-TTS-v3-Turbo-GGUF/.../vieneu-v3-turbo-q8_0.gguf` + `codec.onnx` và `pnnbao-ump/VieNeu-TTS-v3-Nano/.../model.onnx` chưa xác minh được là tồn tại** (kết quả tìm kiếm chỉ thấy repo `pnnbao-ump/VieNeu-TTS-v3-Turbo`). Hãy kiểm tra từng URL (HTTP 200, đúng kích thước) trước khi giữ trong catalog.
- Toàn bộ `sha256` trong catalog đang rỗng → không có kiểm toàn vẹn cho bất kỳ model nào.

### 3.5. Vấn đề front-end văn bản (ảnh hưởng chất lượng mọi model)

- `TextChunker.cleanForSpeech` (`TextProcessing.kt:9-14`) xóa ký tự `* _ # ~ > [ ]` (làm hỏng như `snake_case`, hashtag) và **gộp mọi xuống dòng thành khoảng trắng** trước khi tách câu, nên regex tách câu có `\n` (`:21`) không bao giờ khớp → mất ngắt đoạn.
- Không chuẩn hóa số, ngày, đơn vị, từ viết tắt tiếng Việt ("TP.HCM", "2/9", "5km"…) → Piper tiếng Việt đọc sai. Cần bước normalize trước khi đưa vào model.
- Tách câu theo dấu chấm sẽ cắt sai "TP. HCM", "GS. TS.", số thập phân kiểu "3. 5".

---

## 4. Đề xuất model

Mục tiêu giả định: ưu tiên tiếng Việt chạy offline ổn định trên điện thoại tầm trung (SD778G, 6–8 GB RAM).

### Giai đoạn 1 — Làm cho bộ hiện có chạy thật (ưu tiên cao nhất)

| Việc | Chi tiết |
| :-- | :-- |
| Piper tiếng Việt | Dùng gói **đã chuyển đổi cho sherpa-onnx** (`vits-piper-vi_VN-*` của k2-fsa; **[Cần kiểm tra]** tên chính xác và giấy phép từng giọng trên trang `tts-models`). Tải cả `tokens.txt` + `espeak-ng-data` cùng gói, bỏ fallback `.onnx.json` |
| Piper tiếng Anh | Tương tự, dùng bản `vits-piper-en_US-lessac-medium` của k2-fsa |
| Kokoro | Chuyển sang gói `kokoro-multi-lang-v1_0` (hoặc `kokoro-int8-multi-lang-v1_0` để nhẹ hơn) từ k2-fsa; đồng thời nâng sherpa-onnx lên ≥ 1.11.x. Chỉ quảng bá là tiếng Anh/Trung |
| Toàn vẹn | Điền `sha256` thật cho mọi file; kiểm tra tất cả file trong `spec.files` khi đánh dấu "installed" |
| Catalog | Tạm ẩn hoặc gắn nhãn "Thử nghiệm — chưa khả dụng" cho VieNeu Nano/Turbo cho tới khi có engine chạy được |

### Giai đoạn 2 — Thêm một model tiếng Việt chất lượng cao hơn

**Ứng viên chính: VieNeu-TTS v3 Nano** (nhẹ, nhanh trên CPU; theo upstream nhanh ~3× Turbo fp32 trên CPU nhưng chất lượng thấp hơn, đặc biệt tiếng Anh/song ngữ).
- Cách làm khả thi nhất: dùng **ONNX Runtime Android (AAR) từ phía Kotlin** để dựng pipeline từng graph (text encoder → duration → estimator → codec decoder) trước, đo RTF thật, rồi mới cân nhắc chuyển xuống C++. Sẽ nhanh hơn nhiều so với viết bằng C++ ngay từ đầu.
- Cần port hoặc tích hợp phonemizer (sea-g2p hoặc tương đương) — đây là phần việc lớn nhất.
- Giấy phép: tài liệu cộng đồng ghi Apache-2.0 cho các thành phần Turbo/Nano; **[Cần kiểm tra]** trực tiếp trên model card trước khi phát hành.

**Phương án dự phòng, ít rủi ro hơn:** Piper tiếng Việt với giọng thứ hai (nhẹ hơn) làm lựa chọn "nhanh" bên cạnh giọng medium, cùng một engine, không cần code mới.

### Giai đoạn 3 — Tùy chọn / nâng cao

| Model | Nhận định |
| :-- | :-- |
| **VieNeu v3 Turbo (chất lượng cao nhất, voice cloning)** | Chỉ nên làm sau Nano. Cần quantize (một dự án cộng đồng, `StableDiffusionVN/lazibook`, đã đóng gói Turbo dạng 4-bit/8-bit cùng codec ONNX chạy on-device — có thể tham khảo cách làm). Hạ kỳ vọng: không hứa real-time, đánh dấu "máy mạnh/thử nghiệm" |
| **Vulkan cho Turbo** | Bỏ khỏi cam kết ban đầu. Adreno + ggml-vulkan hay gặp lỗi driver/hiệu năng; phải benchmark thật so với CPU trước khi bật `AUTO → GPU`. Nếu không nhanh hơn rõ rệt, bỏ nhánh Vulkan để giảm kích thước và thời gian build |
| **MMS-TTS tiếng Việt (Meta)** | Có thể chạy qua sherpa (VITS) như một lựa chọn gọn nhẹ, nhưng chất lượng thấp hơn và giấy phép **CC-BY-NC** (không dùng thương mại) — chỉ dùng nếu app phi thương mại. **[Cần kiểm tra]** có gói sherpa sẵn cho `vie` |

### Thứ tự khuyến nghị

1. Sửa P0/P1 ở §2 (cancel, try/catch, probe, nhãn GPU/NNAPI, `debug`).
2. Làm Piper + Kokoro chạy đúng bằng gói k2-fsa, nâng sherpa-onnx, thêm hash.
3. Ẩn Nano/Turbo, xóa hứa hẹn "voice cloning" và "Vulkan 48 kHz" khỏi UI.
4. Chuẩn hóa văn bản tiếng Việt (§3.5).
5. Prototype VieNeu Nano qua ONNX Runtime/Kotlin → đo RTF → quyết định có chuyển xuống C++.
6. Turbo + cloning: sau cùng, chỉ khi Nano đã ổn định.

---

## 4b. Đề xuất: Voice cloning offline

**Model có thể clone offline**

| Model | Clone | Ghi chú |
| :-- | :-- | :-- |
| Piper, Kokoro | Không | Chỉ dùng giọng có sẵn, không có đường vào cho mẫu giọng |
| VieNeu v3 Nano | Có | Theo upstream: 11 giọng có sẵn + clone; nhanh, chất lượng thấp hơn (nhất là tiếng Anh), 24 kHz |
| VieNeu v3 Turbo | Có | Theo upstream: clone từ mẫu 3–8 giây, tự khử nhiễu mẫu, 48 kHz, có đường chạy ONNX trên CPU; nặng hơn Nano |

Cộng đồng (`StableDiffusionVN/lazibook`) đã đóng gói riêng các encoder clone cho Nano (codec, reference, speaker, denoiser) chạy on-device, nên hướng này khả thi trên điện thoại. **[Cần kiểm tra]** cấu trúc file thực tế trước khi dựa vào.

**Pipeline cần có (hiện chưa có cái nào)**

1. **Chuẩn hóa mẫu giọng:** đọc WAV/M4A → mono → resample đúng sample rate của encoder → cắt khoảng lặng đầu/cuối → giới hạn 3–8 giây.
2. **Khử nhiễu mẫu:** graph denoiser (có trong gói encoder của Nano).
3. **Encoder tham chiếu:** mẫu → embedding người nói + mã codec tham chiếu. Chạy một lần, **cache kết quả theo từng mẫu giọng** (lưu cạnh file mẫu trong `voice_cloning_refs/`) để không phải encode lại mỗi lần đọc.
4. **Đưa vào bước sinh:** embedding/mã tham chiếu được truyền vào text encoder/estimator (Nano) hoặc làm tiền tố prompt cho backbone (Turbo), rồi qua codec decoder ra PCM.
5. **Phonemizer tiếng Việt (sea-g2p hoặc tương đương):** bắt buộc cho cả hai model, và là phần việc lớn nhất.

**Thay đổi trong code hiện tại**

- `SynthesisRequest.reference_audio_path` (`tts_engine.h`) đang nhận nhưng bị bỏ qua: đổi thành "voice id" trỏ tới embedding đã cache, thay vì đường dẫn file thô.
- Thêm bước "tạo giọng clone" riêng (nút trong `ModelsScreen`/`VoicePickerBottomSheet`): chọn file → encode → lưu thành một `VoiceProfile` có `isCloned = true`. Khi đọc chỉ cần chọn voice, không truyền lại file.
- `ModelCatalog`: tách `supportsVoiceCloning` theo model thật sự có encoder; thêm các file encoder vào `files` của Nano/Turbo và điền sha256.
- `ModelRepository.resolvePaths`: hiện chọn "file `.onnx` đầu tiên"; cần ánh xạ rõ theo tên vai trò (`text_encoder`, `estimator`, `codec_decoder`, `speaker_encoder`, `denoiser`…).

**Lộ trình**

1. Chạy Nano end-to-end bằng ONNX Runtime Android ở Kotlin (giọng có sẵn), đo RTF trên máy thật.
2. Thêm nhánh clone cho Nano (denoise → encode → cache → sinh), thử với vài mẫu giọng thật.
3. Nếu RTF chấp nhận được và muốn chất lượng cao hơn, thêm Turbo với quantize (lazibook dùng 4-bit/8-bit cho backbone) và đo lại.
4. Trong lúc chưa xong, **ẩn mục Voice Cloning khỏi UI** để tránh bấm vào chức năng chưa có.

**Rủi ro kỹ thuật cần biết**

- Chất lượng clone phụ thuộc mạnh vào mẫu: nhiễu nền, tiếng vang hoặc quá ngắn sẽ làm giọng lệch; nên ghi lại thông số mẫu tốt nhất khi thử nghiệm.
- Turbo trên Snapdragon 778G có thể chưa đạt thời gian thực (upstream ghi ~0.5× thời gian thực trên Core i5 đời 12); Nano là lựa chọn thực tế hơn cho thiết bị này.
- RAM: encoder + backbone/codec cùng lúc có thể chạm giới hạn; giữ nguyên quy tắc "một engine một model trong RAM" và giải phóng encoder sau khi encode xong.

---


---

## 6. Danh sách việc cần kiểm tra bằng thực nghiệm

1. Build thử sherpa-onnx v1.10.42 → có biên dịch được với `kokoro.lexicon`? Sau khi nâng ≥ 1.11.x thì sao?
2. Khởi tạo Piper vi bằng file hiện tại vs gói k2-fsa: so sánh lỗi.
3. Log `cpuinfo_max_freq` của từng nhân trên Motorola Edge 2021 để xác nhận lỗi ngưỡng 0.78.
4. HTTP HEAD tất cả URL trong `ModelCatalog.kt` (200/404, kích thước thực).
5. ORT static v1.17.1 có NNAPI EP không; benchmark Piper CPU vs NNAPI.
6. Benchmark llama.cpp Vulkan vs CPU trên Adreno 642L với một GGUF nhỏ để quyết định giữ hay bỏ Vulkan.
