# Báo cáo tiến độ công việc NexoTTS

## 1. Đã làm (Completed)
- **Kiến trúc & Model**: Thêm `@Serializable enum class VieNeuDialect { AUTO, NORTH, CENTRAL, SOUTH }`, bổ sung `dialect` và `refText` vào `VoiceProfile`, `TtsSynthesisParams`, và `ClonedTurboVoiceRecord`.
- **Phonemizer theo vùng miền (Dialect G2P)**: Cập nhật `SeaG2pPhonemizer` để chuyển đổi IPA theo vùng miền (Bắc, Trung, Nam, Tự động) sử dụng chính xác các token có trong `tokenizer_v3_turbo.json` (ví dụ: `j`, `ɹ`, `ɾ`, `ʃ`, tone `6 -> 4`), đảm bảo không phát sinh token không hợp lệ (`<|unk|>`).
- **Xử lý âm thanh & Tốc độ (WSOLA Time-Stretch)**: Triển khai thuật toán WSOLA pitch-preserving time-stretching trong `VieNeuAudioDsp.kt`, tích hợp tham số `speed` và ánh xạ `noiseScale` sang `temperature` cho cả VieNeu Turbo ONNX, GGUF (`VIENEU_TURBO`) và dịch vụ System TTS.
- **Nhân bản giọng nói (Voice Cloning)**: Cập nhật `VoiceCloningScreen` và `StudioViewModel` để ưu tiên engine `VieNeu-TTS v3 Nano` (giữ ngữ điệu & accent từ file mẫu gốc), đồng thời hỗ trợ chọn engine Turbo, nhập transcript mẫu (`ref_text`) và tùy chọn lọc tạp âm Denoiser.
- **Giao diện & Tài nguyên (UI / M3)**: Thêm bộ chọn vùng miền `VieNeuDialectSelector`, thanh điều chỉnh expressiveness (`noiseScale`), chuỗi ngôn ngữ đầy đủ trong `values/strings.xml` và `values-vi/strings.xml`.
- **Unit Tests**: Xây dựng và bổ sung các test case trong `VieNeuComponentsTest.kt` cho G2P dialect, voice store, và WSOLA time-stretching.

## 2. Đang làm (In Progress)
- Thực thi và xác thực unit test (`./gradlew :core:native-tts:testDebugUnitTest`) cũng như kiểm tra biên dịch Kotlin toàn dự án.

## 3. Chưa làm (Pending / Next Steps)
- Không còn hạng mục tồn đọng lớn nào ngoài việc kiểm tra kết quả test cuối cùng trên môi trường Gradle.
