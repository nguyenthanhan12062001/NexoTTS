# Trạng Thái Công Việc NexoTTS (danglam.md)

Cập nhật lúc: 2026-12-17

## 1. Mục tiêu kiến trúc hiện tại
Hoàn thiện nền tảng **VieNeu-TTS v3 Turbo GGUF BF16 + MOSS Audio Tokenizer Nano 48 kHz + Vulkan GPU offload** để vận hành ổn định trên thiết bị di động và làm bệ phóng trực tiếp cho **các model GGUF lớn (~600 MB)**.

## 2. Những việc đã hoàn thành trong mã nguồn (Completed — chờ build & test trên thiết bị thật)
- **Nền tảng C++/JNI cho VieNeu GGUF + Vulkan GPU Offload + MOSS 48 kHz (`vieneu_engine.cpp`, `nexo_tts_jni.cpp`, `CMakeLists.txt`):**
  - Bật `LLAMA_LOAD_MODE_MMAP` để stream trọng số GGUF BF16 (~292 MB) và model lớn (~600 MB) trực tiếp qua mmap, giảm áp lực đỉnh RAM.
  - Đọc `/proc/meminfo` (`MemAvailable`) và kích thước `.gguf` để co giãn `n_ctx` (`2048` → `1536` → `1024`) theo RAM trống.
  - Thiết lập **bậc thang GPU offload Vulkan** (`999` layers + `offload_kqv` → hybrid `16` layers → hybrid `8` layers → fallback CPU) và xuất tên GPU/backend thực qua `nativeActiveBackendName()`.
  - Hỗ trợ nạp điều kiện giọng từ JSON (`voices_turbo.json` / `voices.json` / file `.json` với `ref_text` + `ref_codes`), **tái sử dụng KV-cache prefix** (`llama_memory_seq_rm`) giữa các chunk cùng giọng, chặn lặp vô hạn (`sameRun`/`twoCycleRun`) và giới hạn frame chống bịa cuối câu ngắn (`computeTurboSpeechBudget`).
  - Gia cố `MossCodecDecoder` (ONNX Runtime C API): đọc đúng `ONNXTensorElementDataType` (`INT64` vs `INT32`) và shape thực tế (`(1, 1, T)`, `(1, n_vq, T)`, `(1, T, n_vq)`, `(1, T)`), cắt frame đệm `455` ở đuôi và lọc `std::isfinite` cho PCM 48 kHz.
  - Thêm tùy chọn `NEXO_ARM64_DOTPROD` trong `CMakeLists.txt` song song với `GGML_CPU_KLEIDIAI=ON`.
- **Catalog, Repository, Executor & System TTS cho BF16 & Model ~600 MB:**
  - Mở `vieneu-v3-turbo` (`isAvailable = true`, `requiresLocalImport = true`) và thêm cấu hình **`vieneu-v3-600m-gguf`** (`VieNeu-TTS Large ~600MB (GGUF · Vulkan)`).
  - `ModelRepository`: nhận diện linh hoạt mọi cặp `.gguf` + codec MOSS `.onnx` (>= 4 KB) trong thư mục model khi người dùng nhập tệp từ máy, không khóa cứng tên file GGUF duy nhất; nạp `voices_turbo.json` / `voices.json` và `sea_g2p.bin` tùy chọn.
  - `NativeInferenceExecutor` & `NexoSystemTtsService`: đồng bộ `VieNeuChunker` + `SeaG2pPhonemizer` / `SeaViNormalizer` và chèn khoảng nghỉ ngữ nghĩa (`VieNeuGapType` `0.70s / 0.50s / 0.30s`) qua `VieNeuAudioDsp.pausePadSamples` ở 48 kHz.
  - `ModelsScreen` & chuỗi giao diện (`values/strings.xml`, `values-vi/strings.xml`): thay nút Download chưa xác minh URL bằng nút **Nhập GGUF + Codec** trực quan và cập nhật mô tả Vulkan GPU offload.
- **Bộ chuẩn hóa tiếng Việt 17 bước (`SeaViNormalizer`) & Giao diện Acoustic Soundwave + Màn hình ngang/Tablet:** Đã hoàn thiện trong mã nguồn từ các đợt trước.

## 3. Việc tiếp theo cần làm khi build & test trên thiết bị thật
- Biên dịch NDK + APK bằng Android Studio / Gradle (`./gradlew assembleDebug`) để xác nhận `CMake` (`glslc` + `llama.cpp 19cce69` + `onnxruntime 1.17.1` + `sherpa-onnx v1.11.5`) liên kết sạch không lỗi symbol.
- Chạy unit tests JVM (`./gradlew :core:model:testDebugUnitTest :core:native-tts:testDebugUnitTest :app:testDebugUnitTest`).
- Import thực tế cặp `.gguf` (~292 MB BF16 và model ~600 MB) + `moss_audio_tokenizer_nano_codec.onnx` + `sea_g2p.bin` trên thiết bị Snapdragon/Adreno thật:
  - Đo tiêu thụ RAM/VRAM, tốc độ (RTF) giữa `Vulkan GPU (all layers)` vs `Vulkan Hybrid (16L/8L)` vs `CPU`.
  - Xác nhận đầu ra tensor của file MOSS 48 kHz `.onnx` và chất lượng giọng khi kèm `voices_turbo.json`.
- Khi có repo Hugging Face chính thức ổn định cho các file GGUF/MOSS, cập nhật URL + `SHA-256` thật vào `ModelCatalog.kt` và đổi `requiresLocalImport = false` nếu muốn hỗ trợ tải 1 chạm.
