# Ghi chú triển khai NexoTTS — Chia 2 phần

Tài liệu này lưu lại toàn bộ thay đổi của **Phần 1** để đối chiếu khi bạn build & test trên máy thật, và danh sách công việc còn lại cho **Phần 2 (VieNeu-TTS v3 & Voice Cloning offline 4b)**.

> **Ghi chú dài hạn:** Dự án là app build cá nhân phục vụ học tập (không thương mại hóa / không phát hành công khai), nên có thể ưu tiên chất lượng và độ tương thích khi chọn model mà không cần loại bỏ các model phi thương mại (như `CC BY-NC-SA 4.0`).

---

## Phần 1 — Đã hoàn thành trong codebase (chờ bạn tự build & test)

### 1. Sửa lỗi crash Piper + `espeak-ng-data` + `tokens.txt`
- `EspeakDataProvisioner.kt` (`core/data`): tải `espeak-ng-data.tar.bz2` từ release `tts-models` của `k2-fsa/sherpa-onnx`, giải nén qua `commons-compress` với kiểm tra chống Zip-Slip (`canonicalPath`), xác minh đủ `phontab`, `phonindex`, `phondata`, `intonations` trước khi atomic rename. Tự sinh `tokens.txt` từ `phoneme_id_map` nếu người dùng import `.onnx.json`.
- `ModelDownloadWorker.kt`: không nuốt lỗi tải `espeak-ng-data`, kiểm tra kích thước `.onnx`/`.gguf` >= 4 KB để chặn LFS pointer lỗi.
- `ModelRepository.kt` / `StudioViewModel.kt` / `NexoSystemTtsService.kt`: tự kiểm tra và khôi phục `espeak-ng-data` + `tokens.txt` trước khi khởi tạo engine.

### 2. Sửa lỗi C++/JNI & CMake (`core/native-tts`)
- `nexo_tts_jni.cpp`:
  - `nativeReleaseModel()` đặt `g_cancel_requested = true` **trước** khi lấy `g_engine_mutex` để hủy tức thì nếu đang đọc dở chunk.
  - Thêm `nativeBeginSession()` để reset cờ hủy theo phiên (không xóa nhầm cờ hủy giữa các chunk).
  - Bọc `try/catch` quanh `g_active_engine->synthesize(...)` để ngoại lệ C++ không làm `std::terminate`.
  - Mở rộng cache key gồm `num_threads`, `noise_scale`, `tokens_file`, `lexicon_file`, `voices_file`, `espeak_data_dir`, `codec_file`.
- `hardware_probe.cpp`:
  - Tách cụm nhân big/little theo bước nhảy tần số tương đối (cùng fallback `cpu_capacity`) thay cho ngưỡng `0.78 × max_freq` (giúp Snapdragon 778G nhận đúng 4 nhân A78 và chọn 4 luồng).
  - Bỏ `ensureLlamaBackendInitialized()` lúc probe; chỉ kiểm tra `libvulkan.so` bằng `dlopen`/`dlsym`/`vkEnumerateInstanceVersion`.
- `sherpa_engine.cpp` & `tts_engine.h`:
  - Truyền `noise_scale` thật từ Studio UI xuống `vits.noise_scale` khi khởi tạo.
  - Nâng cấp cấu hình `sherpa-onnx` (`v1.11.5`): đặt `ttsCfg.silence_scale = 1.0f`, `kokoro.dict_dir = ""` (không dùng `kokoro.lang` vì `lang` chỉ có từ `v1.12.2+`), gắn `ttsCfg.model.debug` theo `NDEBUG` (`0` trong release), sửa nhãn thành `"sherpa-onnx (CPU)"`, khóa provider `"cpu"`.
- `CMakeLists.txt` & `core/native-tts/build.gradle.kts`:
  - Nâng `sherpa-onnx` từ `v1.10.42` lên `v1.11.5`.
  - `glslc` thiếu sẽ tự chuyển `GGML_VULKAN OFF` thay vì lỗi configure.
  - Mặc định build ABI `arm64-v8a` (có thể truyền `-PnexoNativeAbis=arm64-v8a,x86_64` khi chạy emulator x86_64).

### 3. ModelCatalog, Kokoro & Xử lý văn bản tiếng Việt
- `ModelCatalog.kt`: chuyển Kokoro sang gói `csukuangfj/kokoro-int8-multi-lang-v1_0` (`model.int8.onnx`, `tokens.txt`, `voices.bin`, `lexicon-us-en.txt`, `lexicon-gb-en.txt`), gắn nhãn chính xác `English (US / UK)`.
- `ModelRepository.kt`: chọn file `.onnx`/`.gguf` chính theo thứ tự xác định trong `spec.files`, nối nhiều `lexicon*.txt` bằng dấu phẩy cho Kokoro.
- `TextProcessing.kt` (`core/model`) & `CoreModelTest.kt`:
  - Giữ ngắt đoạn `\n` trước khi tách câu, bảo vệ chữ viết tắt (`TP.HCM`, `GS.TS.`, `St.`, `Dr.`) và số thập phân (`3.5`).
  - Thêm `VietnameseTextNormalizer` chuẩn hóa ngày tháng, giờ, đơn vị (`km`, `kg`, `%`, `°C`, `GB`…), tiền tệ/viết tắt và số đếm tiếng Việt khi `languageCode == "vi"`.
- `TtsModels.kt` / `ModelsScreen.kt` / `StudioScreen.kt` / `SettingsScreen.kt`:
  - Thêm `isAvailable = false` cho `vieneu-v3-nano` và `vieneu-v3-turbo`, tạm ẩn khỏi UI cùng phần Voice Cloning stub.

### 4. Nâng cấp đa giọng đọc (`v1.3.0` — Phần 1 mở rộng)
- `ModelCatalog.kt` & `TtsModels.kt`:
  - Thêm **Piper Vietnamese (VIVOS 65 giọng)** (`csukuangfj/vits-piper-vi_VN-vivos-x_low`, ~27.8 MB, 16 kHz, `maxSpeakerId = 64`).
  - Sửa `speakerId` chính xác cho Kokoro v1.0 INT8 (`af_heart = 3`, `am_adam = 11`) và mở thêm 9 giọng US/UK (`af_bella`, `af_nova`, `af_sarah`, `af_sky`, `am_michael`, `am_onyx`, `bf_emma`, `bm_george`, `bm_lewis`, `maxSpeakerId = 53`).
- `StudioScreen.kt`, `StudioViewModel.kt`, `NexoSystemTtsService.kt`:
  - Thêm thanh chọn **Mã giọng đọc (Speaker ID)** trong "Tùy chỉnh giọng đọc" khi model hỗ trợ nhiều speaker, đồng thời clamp `speakerId` theo `0..maxSpeakerId`.

---

## Checklist bạn cần đối chiếu sau khi tự build Phần 1

1. **Build APK & CMake:**
   - [ ] `sherpa-onnx v1.11.5` cấu hình và biên dịch thành công trên NDK với `onnxruntime 1.17.1`.
   - [ ] (Tùy chọn bảo mật chuỗi cung ứng) Chạy `sha256sum` trên file `onnxruntime-*.zip` và `v1.11.5.tar.gz` trong `.cxx` build cache rồi điền `URL_HASH SHA256=...` vào `CMakeLists.txt`.
2. **Test thực tế trên máy (ví dụ SD778G):**
   - [ ] Mở Settings → mục phần cứng hiển thị đúng số nhân lớn (`4` trên SD778G), không crash driver Vulkan khi mở app/Settings.
   - [ ] Tải **Piper Tiếng Việt** → thử văn bản có số, ngày, đơn vị, xuống dòng nhiều đoạn → đổi thanh **Độ biến thiên ngữ điệu (noise)** xem có đổi sắc thái và không crash.
   - [ ] Tải **Kokoro v1.0 INT8** → thử đoạn tiếng Anh US/UK (có thể test cả tốc độ và bấm **Hủy** giữa chừng khi đang đọc nhiều câu).
   - [ ] Xác nhận **SHA-256** thật cho các file của Piper & Kokoro trong `ModelCatalog.kt` (hiện đang để `""`).
3. **Unit test JVM:**
   - [ ] Chạy `./gradlew :core:model:testDebugUnitTest :app:testDebugUnitTest` để kiểm tra `CoreModelTest` và `ExampleRobolectricTest`.

---

## Phần 2 — Sẽ triển khai sau khi Phần 1 chạy ổn (VieNeu Nano/Turbo + Voice Cloning 4b)

1. **Xác minh repo & schema thực tế trước khi code:**
   - Kiểm tra URL thật (HTTP 200, dung lượng, SHA-256) của **VieNeu-TTS v3 Nano** (hoặc bản đóng gói `StableDiffusionVN/lazibook` cho mobile) và kiểm tra chữ ký input/output tensor của từng graph ONNX (`text_encoder`, `duration_predictor`, `estimator`, `codec_decoder`, `speaker_encoder`, `denoiser`).
2. **Phonemizer tiếng Việt (`sea-g2p`):**
   - Port/tích hợp từ điển & luật phát âm `sea-g2p` vào Kotlin hoặc C++ cho VieNeu.
3. **Pipeline VieNeu Nano trên ONNX Runtime Android (ưu tiên Nano trước Turbo):**
   - Chạy thử end-to-end 11 giọng có sẵn (24 kHz) và đo RTF thực tế trên Snapdragon 778G.
4. **Voice Cloning offline (mục 4b):**
   - Chuẩn hóa audio tham chiếu (WAV/M4A → mono, resample theo sample rate encoder, cắt lặng 3–8 giây).
   - Chạy graph denoiser + encoder tham chiếu **một lần**, cache embedding vào `voice_cloning_refs/`.
   - Mở lại UI tạo/chọn giọng clone (`VoiceProfile` `isCloned = true`) trong `ModelsScreen` / `VoicePickerBottomSheet` / `StudioScreen`.
5. **Đánh giá VieNeu Turbo & Vulkan:**
   - Chỉ bật lại `vieneu-v3-turbo` và Vulkan nếu benchmark trên máy thật cho RTF khả dụng; bỏ hẳn Vulkan nếu chậm hoặc kém ổn định hơn CPU.
