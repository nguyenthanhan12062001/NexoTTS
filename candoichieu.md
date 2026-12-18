Sau khi kiểm tra toàn bộ luồng xử lý của VieNeu-TTS v3 Turbo (VieNeuTurboOnnxEngine ở Kotlin ONNX, vieneu_engine.cpp ở C++ GGUF, pipeline chuẩn hóa/G2P và phần UI/ViewModel), nguyên nhân khiến clone giọng tiếng Việt trên bản Turbo bị ngả về giọng Bắc và mất ngữ điệu gốc của file mẫu đến từ 4 nguyên nhân trực tiếp trong kiến trúc & mã nguồn hiện tại:

1. Bộ phiên âm SeaG2pPhonemizer ép toàn bộ văn bản sang âm vị (IPA) miền Bắc
Cả Turbo ONNX (NativeInferenceExecutor.kt:694) và Turbo GGUF (NativeInferenceExecutor.kt:338) đều chuyển văn bản đầu vào qua SeaViNormalizer → SeaG2pPhonemizer.phonemizeChunk().
Trong SeaG2pPhonemizer.kt và SeapPhonemeDict.kt, từ điển sea_g2p.bin chỉ tra cứu theo một khóa duy nhất là mặt chữ (lookupMerged / lookupCommon), không có tham số vùng miền (Bắc / Trung / Nam).
Trường "region" trong voices_v3_turbo.json hiện chỉ dùng để hiển thị nhãn trên UI (ModelCatalog.kt:893), hoàn toàn không tham gia vào G2P hay inference.
Vì sea_g2p.bin xuất IPA theo chuẩn Bắc (cách đọc phụ âm đầu r/d/gi, tr/ch, s/x, vần và hệ thanh điệu chuẩn Hà Nội), mô hình Turbo LM buộc phải phát âm đúng chuỗi IPA miền Bắc đó trước khi điều chỉnh chất giọng.

2. Kiến trúc Turbo ONNX không có reference_encoder (khác biệt lớn so với VieNeu Nano)
Đây là lý do chính khiến ngữ điệu, nhấn nhá, nhịp thở không còn bám sát file âm thanh đưa vào như bản Nano:
- Thành phần Style / Prosody Tokens: VieNeu v3 Nano (VieNeuNanoEngine.kt) có codec_encoder.onnx + reference_encoder.onnx trích styleTokens [50, 256] theo chuỗi thời gian, đưa vào cả text_encoder và mọi bước Flow-Matching (vector_estimator) + dự đoán thời lượng (duration_predictor); trong khi VieNeu v3 Turbo ONNX (VieNeuTurboOnnxEngine.kt) không có reference_encoder hay styleTokens.
- Style Token trong Prompt: Nano dùng chuỗi style [1, 50, 256] từ audio mẫu; Turbo gán cứng defaultStyleTokenId = 16 (<|reserved_3|>) ở row[0] (buildRows, dòng 394). Trường "style" trong voices_v3_turbo.json bị bỏ qua ở VieNeuVoiceStore.kt:87.
- Hệ quả trên Turbo ONNX: speaker_emb (192 chiều) chỉ là vector gộp trung bình theo thời gian: Trong embedRows() (dòng 429–433) và embedSingleTokenRow() (dòng 450–454), computeSpeakerAnchor(voice.speakerEmb) được cộng đều giống hệt nhau lên mọi token. Vector này chỉ giữ màu giọng / âm sắc trung bình (timbre), không chứa thông tin ngữ điệu lên xuống, tiết tấu hay cách ngắt nghỉ của người nói.
- refCodes truyền vào prompt bị thiếu ref_text đối chiếu: Trong VieNeuTurboOnnxEngine.buildRows() (dòng 384–409), prompt có dạng:
  `[16 (<|reserved_3|>), 3 (<|TEXT_PROMPT_START|>), ...phoneIds(văn bản cần đọc), 4 (<|TEXT_PROMPT_END|>, 7 (<|audio_ref_slot|>) + refCodes[0..T-1]]` (cắt tối đa 8 giây, ~100 frame).
  Chuỗi mã âm thanh refCodes từ moss_audio_tokenizer_encode.onnx được nối vào mà không có phiên âm/nội dung mẫu (ref_text) đi kèm (ClonedTurboVoiceRecord và voices_v3_turbo.json đều không lưu ref_text).
  Do không thể đối chiếu từng từ mẫu người nói đã luyến láy/phát âm thế nào, LM Qwen 131M chủ yếu bám vào phoneIds (IPA miền Bắc) và prior ngữ điệu mặc định khi huấn luyện (trong voices_v3_turbo.json, 15/25 preset là giọng Bắc và default_voice là "Hải Đăng" – Bắc).

3. VoiceCloningScreen mặc định ưu tiên đẩy clone sang Turbo ONNX và Turbo ONNX cố định tham số sinh
Trong StudioViewModel.enrollClonedVoice() (StudioViewModel.kt:232–238), nếu máy đã cài vieneu-v3-turbo-onnx-fp32 và người dùng không chọn riêng giọng Nano trước đó (ví dụ đang đứng ở Piper/Kokoro hoặc Turbo), app mặc định chọn turboId thay vì nanoId.
Khi sinh tiếng nói cho Turbo ONNX (NativeInferenceExecutor.kt:699–703), turbo.infer(...) dùng cứng tham số mặc định (temperature = 0.8f, topK = 25, topP = 0.95f, repetitionPenalty = 1.2f, frameCap = true) và không truyền params.speed, đồng thời VoiceCloningScreen bật sẵn enableDenoise = true (VoiceCloningScreen.kt:103) — làm triệt tiêu bớt sắc thái tự nhiên của file thu gốc.

4. Trường hợp dùng bản Turbo GGUF (VIENEU_TURBO trong C++)
Nếu đang chọn model GGUF (vieneu-v3-turbo / vieneu-v3-600m-gguf):
- vieneu_engine.cpp:286–335 (loadTurboSpeakerReference) chỉ nhận reference_audio_path khi file có đuôi .json (chứa ref_text + ref_codes). Nếu chọn file .wav/.mp3 từ ModelsScreen, C++ bỏ qua file audio mẫu và rơi về dùng preset trong voices_turbo.json / voices.json theo speaker_id (mặc định 0), tức phát ra giọng preset Bắc mặc định.
- Trong ModelCatalog.kt (dòng 708, 772) vẫn khai báo supportsVoiceCloning = true cho 2 model GGUF này dù C++ chưa có bộ mã hóa audio → ref_codes.
