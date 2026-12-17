# Trạng Thái Công Việc NexoTTS (danglam.md)

Cập nhật lúc: 2026-12-17

## 1. Những việc đang làm (In Progress)
- **Nâng cấp Bộ chuẩn hóa văn bản tiếng Việt (`SeaViNormalizer` / `VietnameseTextNormalizer`):**
  - Chuyển đổi toàn bộ pipeline 17 bước từ Rust sang Kotlin (`ViNumberWords`, `EnNumberWords`, `ViNumerical`, `ViNormalizerResources` với tài nguyên `vi_bigrams.txt` và `brands.tsv` tải lấp qua classpath để tránh giới hạn kích thước bytecode `<clinit>`).
  - Tích hợp chuẩn hóa ngày tháng, giờ, số đếm, tiền tệ, phần trăm, đơn vị đo lường và bảo vệ thẻ `<en>...</en>` / `<|emotion_k|>`.

## 2. Những việc chuẩn bị làm (Upcoming)
- **Chuẩn bị nền tảng VieNeu-TTS v3 Turbo GGUF BF16:**
  - Cập nhật cấu hình mô hình `vieneu-v3-turbo` trong `ModelCatalog.kt`, `ModelRepository.kt`, `NativeInferenceExecutor.kt` và C++ (`vieneu_engine.cpp`) để hỗ trợ GGUF BF16 (292 MB), MOSS Audio Tokenizer Nano codec 48 kHz và Vulkan GPU offload.
- **Xây dựng lại giao diện Sóng âm & Hỗ trợ Màn hình Ngang (Acoustic Soundwave UI & Landscape / Tablet Support):**
  - Nâng cấp `NexoTheme.kt` với Google Fonts (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`) và bảng màu Studio chuyên nghiệp.
  - Tạo `NexoWaveform.kt` (`AcousticWaveCanvas`, `InteractiveWaveformSeekBar`, `EqualizerPulseIcon`).
  - Xóa bỏ ràng buộc `widthIn(max = 680.dp)` trên `NavHost` trong `MainActivity.kt`, thiết kế lại các màn hình Studio, Library, Models, Settings theo dạng 2-pane console thích ứng tốt với màn hình ngang và thiết bị lớn.
