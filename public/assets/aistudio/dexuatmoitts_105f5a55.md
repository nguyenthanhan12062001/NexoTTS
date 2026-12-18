# ĐẶC TẢ NÂNG CẤP NEXOTTS

Phiên bản 2.0 (hợp nhất) · 2026-12-18
Tài liệu này thay thế bản gồm ba phần rời (A, B, C). Mọi hạng mục đã được sắp lại theo chủ đề, dùng chung một cách đánh mã và một lộ trình triển khai duy nhất.

---

## 1. Tổng quan

### 1.1 Mục tiêu
1. Biến phần đọc tài liệu/EPUB thành một trải nghiệm hoàn chỉnh như ứng dụng nghe sách.
2. Làm cho Studio gọn hơn, nhanh hơn khi thử giọng và soạn văn bản.
3. Cho phép tạo và chia sẻ âm thanh dài mà không phải đứng canh.

### 1.2 Phạm vi
Giao diện và tính năng. Không bao gồm: API key, cấu hình build/CI, các file tài liệu cũ trong dự án.

### 1.3 Nguyên tắc chung
- Giữ định hướng **Minimal Utility**: không nhãn AI, không hiệu ứng phát sáng, gradient hay glassmorphism làm điểm nhấn.
- Tái dùng thành phần sẵn có trước khi tạo mới (`StudioViewModel`, `DocumentSession`, `AudioStreamPlayer`, `NexoPlaybackService`, `SynthesisCompletionNotifier`, `WavToM4aConverter`, `NativeInferenceExecutor`).
- Chỉ hiển thị tùy chọn mà engine hiện tại hỗ trợ.
- Chuỗi giao diện thêm đồng thời vào `values/strings.xml` (EN) và `values-vi/strings.xml` (VI); không để chuỗi cứng trong Compose.
- Mọi điều khiển mới có `contentDescription` và `testTag` (`snake_case`).
- Thao tác nặng phải hủy được và không khóa toàn bộ giao diện.
- Trường dữ liệu mới luôn có giá trị mặc định để dữ liệu đã lưu từ phiên bản cũ vẫn đọc được.

### 1.4 Mã hạng mục

| Nhóm | Mã | Nội dung |
|---|---|---|
| Điều hướng | N | Thanh dưới mới, Models vào Cài đặt, onboarding |
| Đọc tài liệu | D1–D6 | Chương, kệ sách, phát nền, màn đọc, giọng riêng, giai đoạn sau |
| Studio | S1–S3 | Thẻ nhanh, nghe thử, preset |
| Tạo và xuất | T1–T2 | Hàng đợi tạo nền, chia sẻ nhanh |

Đối chiếu với bản cũ: F1 → D4 · F2 → T1 · F3 → S3 · F4 → T2 · F5 → S2 · B1 → N · R1–R6 → D1–D6 · Phần C → S1.

---

## 2. Quyết định đã chốt

1. Đọc tài liệu/EPUB thành **tab riêng**; Models chuyển vào **Cài đặt**.
2. Thanh dưới gồm: **Studio · Đọc · Thư viện · Cài đặt** (tab Thư viện có thể đổi tên hiển thị thành "Âm thanh" để không nhầm với kệ sách; chốt khi làm UI).
3. Phát nền kiểu trình phát nhạc cho phần đọc; vòng lặp đọc tách khỏi ViewModel.
4. Thẻ nhanh **chèn tại con trỏ**; mở rộng thẻ chỉ gồm loại model hỗ trợ hoặc app tự xử lý.
5. Năm tính năng Studio/Tạo/Xuất: nghe thử đoạn đầu, preset, chia sẻ nhanh, hàng đợi tạo nền, hiển thị đánh dấu khi đọc (gộp vào D4).
6. Spec UI/UX gốc ("2 khu vực chính") cần cập nhật theo cấu trúc mới (xem mục 9.3).

---

## 3. Lộ trình triển khai

| Giai đoạn | Hạng mục | Quy mô* | Phụ thuộc | Lý do xếp ở đây |
|---|---|---|---|---|
| **1. Sửa lỗi và nền giao diện** | N (điều hướng, onboarding) | Vừa | — | Quyết định vị trí mọi màn khác |
| | S1.1–S1.3 (chèn tại con trỏ, thẻ nghỉ/`<en>`, hành vi theo engine) | Nhỏ–Vừa | — | Sửa lỗi hiện tại, giá trị thấy ngay |
| | S2 (nghe thử) | Nhỏ | — | Tái dùng gần hết pipeline |
| | T2 (chia sẻ nhanh) | Nhỏ | — | Đã có nền, chủ yếu sửa định dạng |
| **2. Dữ liệu cho Đọc và preset** | D1 (mô hình chương) | Vừa | — | Nền cho kệ sách và màn đọc |
| | D2 (kệ sách) | Vừa | D1 | |
| | S3 (preset) | Vừa | — | D5 cần dùng |
| **3. Phát nền và màn đọc** | D3 (phát nền, tách điều phối) | Lớn | — | Quyết định vòng đời của cả phần Đọc |
| | D4 (màn đọc, tô sáng, mục lục) | Vừa–Lớn | D1, D3 | |
| | D5 (giọng riêng mỗi sách) | Nhỏ | D1, S3 | |
| **4. Tạo nền và mở rộng** | T1 (hàng đợi tạo nền) | Lớn | Nên làm sau D3 | Dùng lại mẫu service/controller của D3 |
| | S1.4–S1.5 (thẻ nâng cao, tô màu thẻ) | Vừa | S1.3 | Cần xác nhận hành vi từng engine |
| | D6 (OCR, tạo trước theo chương) | Lớn | D1, T1 | |

\* Quy mô chỉ là ước lượng sơ bộ, cần chốt lại sau khi đọc kỹ code từng module.

---

## 4. N — Điều hướng và onboarding

### N1. Thanh điều hướng
| Vị trí | Tab | Ghi chú |
|---|---|---|
| 1 | Studio | Nhập văn bản, tạo giọng nói |
| 2 | Đọc | Kệ sách và trình đọc (mới, biểu tượng sách) |
| 3 | Thư viện | Âm thanh đã tạo; đề xuất tên hiển thị "Âm thanh" |
| 4 | Cài đặt | Có nhóm "Giọng đọc và model" |

Màn rộng dùng rail như hiện tại; badge cập nhật trên Cài đặt giữ nguyên.

### N2. Đưa Models vào Cài đặt
1. `RouteDocumentReader` trở thành điểm đến cấp cao nhất; `RouteModels` thành màn con mở bằng điều hướng thường (có nút quay lại), không còn qua `navigateTopLevel`.
2. Cài đặt đã có lối vào Models (`onOpenModels`); đưa thành nhóm nổi bật đầu danh sách.
3. Mọi lối tắt "Mở Models" hiện có (lỗi trong Studio, bộ chọn giọng, các màn khác) giữ hoạt động, đổi sang điều hướng thường.
4. Tải model xong từ lối tắt thì quay lại đúng màn đã mở lối tắt.
5. Badge trên tab Cài đặt khi **chưa cài model offline nào**.

### N3. Onboarding tối thiểu
Lần đầu mở app: chọn ngôn ngữ → gợi ý một giọng mặc định kèm dung lượng → tải → vào Studio hoặc Đọc; có nút "Để sau". Bỏ việc xin quyền thông báo ngay khi mở app (`MainActivity` đang làm); xem quy tắc xin quyền ở mục 9.2.

### N4. Nghiệm thu
- [ ] Thanh dưới hiện Studio · Đọc · Thư viện · Cài đặt, không còn tab Models.
- [ ] Từ lỗi "chưa có model" trong Studio: mở Models, tải xong, quay lại Studio được.
- [ ] Máy mới chưa có model: Cài đặt có badge, onboarding dẫn tới tải giọng.
- [ ] Chia sẻ file EPUB/PDF vào app mở thẳng tab Đọc đúng tài liệu.

---

## 5. D — Phân hệ Đọc tài liệu / EPUB

### 5.0 Hiện trạng
- `DocumentSession` có `chunks`, `currentChunkIndex`, `bookmarks`; `jumpToDocumentChunk` và hẹn giờ ngủ (`SleepTimerState`) đã có; trình đọc điều hướng bằng phân trang chunk và chip bookmark.
- `extractEpub` đọc thứ tự chương theo OPF (spine) rồi **ghép toàn bộ thành một chuỗi**: mất cấu trúc chương, không có mục lục, bìa, tác giả. PDF chỉ trích xuất văn bản.
- Màn Đọc chỉ mở được từ Studio hoặc khi nhận file chia sẻ.
- `NexoPlaybackService` chỉ là foreground service `mediaPlayback` với thông báo tĩnh (khoảng 35 dòng), chưa có nút điều khiển hay MediaSession. Vòng lặp đọc (`readerJob`) nằm trong `StudioViewModel`; chưa có audio focus hay xử lý ngắt tai nghe; dự án chưa có thư viện media.

### D1. Mô hình chương (nền tảng)

**Yêu cầu**
1. Giữ cấu trúc chương khi trích xuất EPUB. Tiêu đề lấy từ mục lục (EPUB 3: `nav`; EPUB 2: `toc.ncx`); nếu không có thì từ thẻ tiêu đề của file chương; nếu vẫn không có thì "Phần N".
2. Bỏ qua hoặc cho phép bỏ qua các mục không phải nội dung (bìa, bản quyền, mục lục); mặc định không đọc mục lục.
3. Lấy **tác giả** và **ảnh bìa** từ metadata OPF; thiếu bìa thì tạo bìa chữ (tên sách trên nền màu theo hash tên).
4. Chia chunk **không vượt ranh giới chương**.
5. TXT: một chương. PDF: một chương, hoặc tách theo outline nếu có.
6. EPUB có DRM hoặc không đọc được: báo lỗi rõ ràng, không tạo tài liệu rỗng.

**Dữ liệu**
```kotlin
@Serializable
data class DocumentChapter(
  val index: Int,
  val title: String,
  val startChunkIndex: Int,
  val chunkCount: Int,
)

@Serializable
data class DocumentSession(
  // các trường hiện có giữ nguyên
  val author: String = "",
  val coverPath: String? = null,
  val chapters: List<DocumentChapter> = emptyList(),
  val voiceId: String? = null,          // D5
  val speechPresetId: String? = null,   // D5
  val lastOpenedAtEpochMs: Long = 0L,
)
```
- Ảnh bìa lưu thành file riêng trong bộ nhớ app (thu nhỏ vừa đủ), không nhúng vào JSON.
- Tài liệu cũ chưa có chương: coi là một chương; cho "Phân tích lại" nếu còn file gốc.

**Nghiệm thu**
- [ ] EPUB mẫu có mục lục: chương đúng thứ tự và tên.
- [ ] Không chunk nào trộn nội dung hai chương.
- [ ] Mở tài liệu đã lưu từ phiên bản trước: không mất vị trí đọc và bookmark.
- [ ] EPUB không có bìa hiện bìa chữ; EPUB lỗi hiện thông báo rõ.

### D2. Kệ sách (màn hình tab Đọc)

1. Lưới (hẹp 2 cột, rộng nhiều cột hơn) hoặc danh sách; ghi nhớ lựa chọn.
2. Mỗi mục: bìa, tên, tác giả, thanh tiến độ và phần trăm đã nghe, nhãn EPUB/PDF/TXT.
3. Đầu màn hình: thẻ **"Đọc tiếp"** cho tài liệu mở gần nhất, nút phát ngay, hiện chương và vị trí.
4. Nút "+" mở bộ chọn tệp (EPUB, PDF, TXT); hiện tiến trình trích xuất; lỗi hiện trên mục đang thêm.
5. Menu mục: Mở, Đánh dấu đã đọc xong, Đổi tên, Xóa (có hoàn tác).
6. Tìm theo tên/tác giả; sắp xếp theo gần đây, tên, tiến độ.
7. Trạng thái trống: lời nhắc ngắn và nút "Thêm tài liệu".
8. Văn bản từ Studio có thể "Đưa sang Đọc" (nguồn `EDITOR`) và hiện như một mục trên kệ.

**Nghiệm thu**
- [ ] Mở tab Đọc thấy ngay thẻ "Đọc tiếp" nếu có tài liệu đang đọc dở.
- [ ] Thêm EPUB: xuất hiện trên kệ với bìa, tác giả, tiến độ 0%.
- [ ] Xóa có hoàn tác; sắp xếp và tìm kiếm chạy tốt trên danh sách dài.

### D3. Phát nền kiểu trình phát nhạc

**Yêu cầu chức năng**
1. **MediaSession** và thông báo kiểu media: tên sách, chương, ảnh bìa; nút Phát/Tạm dừng, Đoạn trước/sau, (tùy chọn) Chương trước/sau.
2. Điều khiển được từ màn hình khóa, tai nghe có dây/Bluetooth và các bề mặt hệ thống dùng MediaSession.
3. **Audio focus:** tạm dừng khi có cuộc gọi hoặc app khác chiếm âm thanh; giảm âm khi có thông báo ngắn; dừng khi rút tai nghe hoặc ngắt Bluetooth (`ACTION_AUDIO_BECOMING_NOISY`). Mặc định tự tiếp tục sau gián đoạn ngắn.
4. **Hẹn giờ ngủ** (hành vi ở D4) hiển thị và chỉnh nhanh được trên thông báo.
5. **Khôi phục:** vị trí lưu mỗi lần đổi chunk; sau khi hệ thống đóng app, chạm thông báo hoặc mở lại đưa tới đúng đoạn, có nút "Đọc tiếp".
6. Tắt màn hình vẫn tạo và phát liên tục, kể cả chuẩn bị trước các đoạn kế (prefetch gapless đã có).
7. Hết sách hoặc người dùng dừng: gỡ thông báo, dừng service, giải phóng engine.

**Yêu cầu kỹ thuật**
1. **Chuyển điều phối đọc khỏi ViewModel:** tạo một lớp độc lập (ví dụ `ReaderPlaybackController`) sống trong service hoặc tầng ứng dụng, sở hữu vòng lặp đọc, vị trí phát và hẹn giờ. `StudioViewModel`/`ReaderViewModel` chỉ quan sát trạng thái và gửi lệnh.
2. Dùng Media3 (`MediaSessionService`) bọc `AudioStreamPlayer` qua một lớp tương thích; phiên bản và cách bọc cần xác nhận khi bắt đầu triển khai.
3. Giữ `foregroundServiceType="mediaPlayback"`; kiểm tra hành vi trên Android 14/15 trở lên.
4. Tạo giọng khi tắt màn hình cần giữ CPU hoạt động (ví dụ wake lock một phần khi đang phát) và **giải phóng đúng lúc** để không hao pin khi tạm dừng.
5. Bảo vệ: nếu máy nóng hoặc pin thấp, giảm tải (ngừng prefetch xa) và thông báo cho người dùng thay vì tự dừng im lặng.
6. Người dùng tắt thông báo hoặc bấm dừng: hủy vòng lặp, gọi hủy tạo giọng hiện tại, giải phóng engine.

**Nghiệm thu**
- [ ] Tắt màn hình, đọc liên tục ít nhất 30 phút trên máy tầm trung, không ngắt giữa các đoạn.
- [ ] Nút trên màn hình khóa và tai nghe Bluetooth phát/tạm dừng/chuyển đoạn đúng.
- [ ] Có cuộc gọi: tự dừng; hết cuộc gọi: tiếp tục theo cấu hình.
- [ ] Vuốt đóng app khỏi danh sách gần đây: không để thông báo "ma", hoặc phát tiếp tục nhất quán với thông báo.
- [ ] Rút tai nghe: dừng ngay, không phát ra loa ngoài.
- [ ] Hẹn giờ ngủ dừng đúng giờ khi màn hình tắt.

### D4. Màn đọc: toàn văn, tô sáng, mục lục, hẹn giờ ngủ

**A. Xem toàn văn (mức đoạn)**
1. Thêm chế độ "Văn bản" trong Document Reader: danh sách cuộn (`LazyColumn`, `key = chunk index`) hiển thị toàn bộ chunk.
2. Chunk đang đọc có nền nhạt theo `primary` và vạch dọc bên trái; chunk đã đọc giảm tương phản nhẹ.
3. Tự cuộn để giữ chunk đang đọc trong vùng nhìn thấy. Khi người dùng tự cuộn tay thì tạm tắt tự cuộn và hiện nút "Về chỗ đang đọc"; chạm nút hoặc khi chunk kế bắt đầu thì bật lại.
4. Chạm chunk → đọc từ chunk đó (`jumpToDocumentChunk`); nhấn giữ → menu: Đánh dấu/Bỏ đánh dấu, Sao chép, Đọc từ đây. Đang phát thì chuyển ngay, không cần xác nhận.
5. Chuyển qua lại giữa chế độ phân trang cũ và chế độ "Văn bản"; ghi nhớ lựa chọn gần nhất.

**B. Mục lục và tiến độ (dựa trên D1)**
1. Nút mở danh sách chương (bottom sheet); chạm chương để nhảy tới chunk đầu của chương; chương hiện tại được tô nổi.
2. Tiêu đề màn: tên sách; dòng phụ: chương hiện tại.
3. Tiến độ theo cả sách và theo chương; bookmark hiển thị kèm tên chương.

**C. Hẹn giờ ngủ** (giữ cơ chế hiện có)
1. Giữ các mốc phút hiện tại.
2. Thêm tùy chọn **"Hết đoạn hiện tại"**.
3. Giảm dần âm lượng trong vài giây cuối trước khi dừng (độ dài đặt trong code, mặc định 5–10 giây).
4. Hiển thị thời gian còn lại trên thẻ trình đọc, Now Playing và thông báo (D3).

**D. Tô sáng cấp câu (giai đoạn sau của D4)**
1. Tách mỗi chunk thành câu (dùng logic tách câu của `TextProcessing.kt`) và tô sáng câu đang đọc.
2. Mốc chuyển câu là **ước lượng**: chia thời lượng âm thanh của chunk theo tỷ lệ số ký tự mỗi câu; nếu engine hoặc dữ liệu SRT cho mốc thật thì ưu tiên mốc thật.
3. Sai lệch vài trăm mili giây là chấp nhận được; phải ghi rõ trong ghi chú phát hành. Chỉ làm khi nghe thử thấy ước lượng đủ tốt.

**Kỹ thuật**
- Tài liệu hàng nghìn chunk: không dựng toàn bộ cây giao diện; chỉ chunk hiện tại thay đổi trạng thái; không tạo luồng cập nhật tần suất cao cho cả danh sách.
- Prefetch gapless hiện có không được hỏng khi nhảy chunk: hủy prefetch cũ trước khi bắt đầu chuỗi mới.

**Nghiệm thu**
- [ ] Chunk đang đọc luôn được tô sáng và nằm trong vùng nhìn khi không tự cuộn tay.
- [ ] Chạm chunk bất kỳ đọc từ đó, không đọc chồng hai chunk.
- [ ] Chạm chương trong mục lục: đọc từ đầu chương đúng chunk.
- [ ] Hẹn giờ "Hết đoạn hiện tại" dừng đúng cuối chunk và có giảm âm lượng.
- [ ] Xoay màn hình hoặc đổi theme không mất vị trí đọc.
- [ ] Tài liệu hơn 2.000 chunk cuộn mượt trên máy tầm trung.

### D5. Giọng và preset riêng cho mỗi sách
1. Mỗi tài liệu lưu `voiceId` và `speechPresetId` (preset: S3); mở lại dùng đúng giọng đã chọn.
2. Màn đọc có hàng điều khiển gọn: giọng, tốc độ, preset; thay đổi chỉ áp cho sách đang mở, không đổi cài đặt chung của Studio.
3. Giọng đã lưu không còn khả dụng: dùng giọng mặc định hiện tại, hiện nhắc nhẹ kèm lối tắt tải lại model.
4. Đổi giọng giữa chừng áp dụng từ chunk kế tiếp, không cắt ngang chunk đang phát.

### D6. Giai đoạn sau
1. **OCR cho PDF quét:** phát hiện PDF không có lớp văn bản, đề nghị chạy OCR trên máy, có tiến trình và hủy được. Công nghệ OCR cần đánh giá (độ chính xác tiếng Việt, dung lượng, hiệu năng) trước khi chốt.
2. **Tạo trước âm thanh theo chương** để nghe offline liền mạch; dùng chung hạ tầng hàng đợi T1.
3. Ước lượng thời gian đọc còn lại của chương và của sách.

---

## 6. S — Studio

### S1. Thẻ nhanh

#### 6.1 Hiện trạng
- `StudioEditorCard` dùng `OutlinedTextField(value: String)` nên không biết vị trí con trỏ; hàm chèn luôn ghép thẻ vào **cuối** văn bản. Màn **Hội thoại** có cùng lỗi (`scriptText + insert`, cắt ở 20.000 ký tự).
- Thanh thẻ chỉ có `[nghỉ 0.5s]`, `[nghỉ 1s]` (mọi giọng offline) và `[cười]`, `[thở dài]`, `[hắng giọng]`, `<en></en>` (chỉ giọng VieNeu). Thẻ `<en>` chèn rỗng, con trỏ không nằm giữa.
- Chưa rõ trình soạn thảo toàn màn hình có thanh thẻ hay không (kiểm tra khi triển khai).

**Thẻ mà model thật sự hỗ trợ**
- Tokenizer VieNeu v3 Turbo/Nano có 5 ô cảm xúc (`<|emotion_0|>`–`<|emotion_4|>`); một cấu hình Turbo khai báo thêm ô 5–7.
- Chỉ **ba ô được gán nghĩa** (trong code `VieNeuChunker` và tài liệu upstream): ô 1 = `[cười]`, ô 2 = `[thở dài]`, ô 3 = `[hắng giọng]`. Upstream ghi đây là tính năng **thử nghiệm**. Cấu hình Nano cũng chỉ ánh xạ ba ô này.
- Code còn nhận tên tiếng Anh (`[chuckle]`, `[sigh]`, `[clear throat]`), dạng không dấu (`[cuoi]`, `[tho dai]`, `[hang giong]`) và token thô `<|emotion_k|>`.
- Ô 0, 4–7 và các ô `reserved_*` chưa có ý nghĩa được công bố: **không đưa ra giao diện**.
- Piper, Kokoro, OpenAI và Google Cloud không có thẻ cảm xúc nội tại.
- Hệ quả: số thẻ cảm xúc **không thể tăng thêm**; đa dạng hóa phải đến từ thẻ do app tự xử lý.

#### S1.1 Chèn tại vị trí con trỏ
1. Bấm thẻ → chèn tại con trỏ; con trỏ nằm ngay sau thẻ.
2. Có **vùng chọn**:
   - Thẻ đơn (nghỉ, cảm xúc): chèn ngay **sau** vùng chọn, giữ nguyên văn bản đã chọn (mặc định, tránh mất nội dung).
   - Thẻ bao quanh (`<en>…</en>` và các thẻ ở S1.4): bọc vùng chọn, con trỏ đặt sau thẻ đóng.
   - Không có vùng chọn: chèn thẻ bao quanh rỗng, con trỏ nằm **giữa** hai thẻ.
3. **Khoảng trắng thông minh:** thêm dấu cách trước thẻ nếu ký tự liền trước không phải khoảng trắng hay đầu văn bản; thêm dấu cách sau thẻ nếu ký tự liền sau không phải khoảng trắng, dấu câu hay cuối văn bản; không tạo hai dấu cách liên tiếp.
4. Giữ focus và bàn phím sau khi bấm chip.
5. Ô nhập chưa từng được chạm: chèn ở cuối như cũ.
6. Áp dụng thống nhất cho: thẻ soạn thảo Studio, trình soạn thảo toàn màn hình (nếu có thanh thẻ), màn Hội thoại (thẻ vai `[Vai A]: ` chèn ở đầu dòng mới tại con trỏ).
7. Thao tác chèn nằm trong lịch sử hoàn tác của ô nhập.

**Kỹ thuật**
1. Chuyển ô nhập sang `TextFieldValue` (có `selection`) hoặc `TextFieldState`; `StudioViewModel.onTextChanged(String)` vẫn là nguồn dữ liệu chính, vùng chọn chỉ giữ ở trạng thái giao diện cục bộ.
2. **Đồng bộ hai chiều:** khi văn bản đổi từ bên ngoài (nhập tài liệu, nhận chia sẻ `ACTION_SEND`/`ACTION_PROCESS_TEXT`, khôi phục bản nháp, xóa nội dung), cập nhật `TextFieldValue`, đưa con trỏ về cuối văn bản mới và không ghi đè khi người dùng đang gõ.
3. Logic chèn là một hàm thuần (văn bản, vùng chọn, thẻ → văn bản mới, vùng chọn mới) để kiểm thử bằng unit test JVM.
4. Tự lưu bản nháp hoạt động đúng với văn bản sau khi chèn.
5. Vượt giới hạn độ dài của ô nhập: không chèn, hiện thông báo ngắn (không cắt ngầm làm hỏng thẻ).

#### S1.2 Bộ thẻ cơ bản
1. **Nghỉ:** các mốc 0.3s, 0.5s, 1s, 2s và mục **"Tùy chỉnh…"** nhập số giây (50 ms–10 s, đúng khoảng `SpeechPauseParser` đang chấp nhận). Gom vào chip **"Nghỉ ▾"**, hai mốc 0.5s và 1s vẫn hiện trực tiếp. Không cần sửa bộ phân tích.
2. **Cảm xúc** (chỉ VieNeu): `[cười]`, `[thở dài]`, `[hắng giọng]`, đánh dấu "thử nghiệm" trong mô tả.
3. **Ngoại ngữ** (chỉ VieNeu): `<en>…</en>` theo quy tắc S1.1.

#### S1.3 Hiển thị và hành vi theo engine
| Nhóm thẻ | VieNeu (Nano/Turbo/GGUF) | Piper / Kokoro | Online |
|---|---|---|---|
| Nghỉ `[nghỉ …]` | Có | Có, nếu đường xử lý chung của app áp dụng (cần xác nhận) | Cần kiểm tra |
| Cảm xúc | Có (thử nghiệm) | Không | Không |
| `<en>…</en>` | Có | Không | Không |
| Đọc từng số, đánh vần (S1.4) | Có | Có | Cần kiểm tra |
| Đổi tốc độ từng đoạn (S1.4) | Có | Có, nếu bước DSP áp dụng được | Không |

- Thanh thẻ chỉ hiện thẻ mà engine đang chọn xử lý được; đổi giọng thì thanh thẻ đổi theo.
- Khi văn bản còn thẻ mà engine bỏ qua: thẻ **không được đọc to**. Cần kiểm tra thực tế Piper/Kokoro với thẻ như `[cười]`; nếu bị đọc ra thành tiếng, thêm bước **gỡ thẻ không hỗ trợ** trước khi gửi cho engine.
- Gợi ý nhẹ, không chặn thao tác: "Giọng này bỏ qua thẻ cảm xúc".

#### S1.4 Thẻ nâng cao do app xử lý
Thẻ do app phân tích trước khi gửi cho engine và **gỡ khỏi văn bản** sau khi xử lý.
1. `[đọc từng số]…[/đọc từng số]` (số điện thoại, mã đơn hàng, số tài khoản) và `[đánh vần]…[/đánh vần]` (viết tắt, mã): xử lý ở bước chuẩn hóa (`VietnameseTextNormalizer`/`SeaViNormalizer`), áp dụng cho mọi engine offline. Cú pháp cuối cùng (tiếng Việt, tiếng Anh hay cả hai) chốt khi triển khai; phải ghi rõ thứ tự ưu tiên giữa thẻ thủ công, từ điển phát âm và chuẩn hóa tự động.
2. `[chậm]…[/chậm]`, `[nhanh]…[/nhanh]` (có thể mở rộng hệ số tùy chỉnh): đổi tốc độ từng đoạn. Khả thi vì app đã tách văn bản theo thẻ nghỉ và có WSOLA trong `VieNeuAudioDsp`; cần mở rộng mô hình đoạn để mang hệ số tốc độ riêng. Engine không hỗ trợ thì bỏ qua thẻ, không báo lỗi. Giới hạn hệ số chốt khi thử nghiệm chất lượng.
3. **SSML cho Online:** hiện app gửi văn bản thường lên Google Cloud TTS (`input.text`) nên SSML không có tác dụng; OpenAI `tts-1` không hỗ trợ thẻ. Có thể chuyển sang `input.ssml` khi văn bản có thẻ phù hợp (nhớ thoát ký tự XML), nhưng **hoãn** cho đến khi có số liệu về mức dùng chế độ Online.

#### S1.5 Tô màu thẻ trong văn bản
- Dùng chuyển đổi hiển thị của ô nhập (ví dụ `VisualTransformation`) để tô `[...]` và `<en>…</en>` bằng màu chủ đạo nhạt; không đổi chuỗi lưu trữ.
- Thẻ không hợp lệ (ví dụ thời lượng nghỉ ngoài khoảng cho phép) tô sắc cảnh báo nhẹ.

**Nghiệm thu S1**
- [ ] Con trỏ giữa câu, bấm `[cười]`: thẻ đúng chỗ, con trỏ ngay sau thẻ.
- [ ] Chọn một từ, bấm `<en>`: từ được bọc; bấm thẻ nghỉ: thẻ nằm sau từ, từ không mất.
- [ ] Con trỏ ở đầu, cuối hoặc sát dấu câu: khoảng trắng đúng, không có hai dấu cách liên tiếp; bàn phím không ẩn.
- [ ] Nhập tài liệu hoặc xóa nội dung rồi chèn thẻ: không crash, không dùng con trỏ cũ lỗi thời; hoàn tác gỡ được thẻ vừa chèn.
- [ ] Màn Hội thoại chèn đúng tại con trỏ.
- [ ] "Nghỉ ▾" chọn được 0.3s, 0.5s, 1s, 2s và nhập tùy chỉnh; nghe đúng thời lượng.
- [ ] Thanh thẻ đổi theo engine; thẻ không được hỗ trợ không bị đọc to.
- [ ] (S1.4) `[đọc từng số]`, `[đánh vần]` đọc đúng với mẫu; thẻ do app xử lý không bao giờ bị đọc thành tiếng.
- [ ] (S1.5) Thẻ được tô màu mà nội dung văn bản gốc không đổi.

### S2. Nghe thử đoạn đầu

**Hiện trạng:** `StudioVoiceSummaryRow` có nút nghe thử nhưng chỉ đọc **câu mẫu cố định** (`studio_preview_sample_vi/en`), chưa đọc văn bản người dùng. Pipeline tạo giọng đầy đủ đã có qua `generateSpeech(...)`; `TtsSynthesisParams` có `streamWhileGenerating`.

**Yêu cầu**
1. Nút **"Nghe thử"** cạnh nút "Tạo giọng nói" (hoặc hành động phụ của nút này).
2. Nội dung: ưu tiên (a) đoạn đang chọn trong trình soạn thảo (nếu hỗ trợ lấy vùng chọn, liên quan S1.1), (b) 1–3 câu đầu.
3. Giới hạn khoảng 200 ký tự hoặc 15 giây ước tính; cắt ở ranh giới câu.
4. Dùng **đúng pipeline** tạo thật (chuẩn hóa, thẻ S1, từ điển phát âm, giọng, preset, thông số) để kết quả đại diện cho kết quả cuối.
5. Phát ngay; ưu tiên streaming nếu engine hỗ trợ; hiện "Đang chuẩn bị…" khi chưa có âm thanh.
6. **Không lưu vào Thư viện**; ghi cache tạm và xóa sau khi dùng hoặc khi mở app; dùng lại cache theo băm (văn bản, giọng, thông số).
7. Sau khi nghe: hai hành động gọn **"Tạo toàn bộ"** và **"Đổi giọng"**.
8. Hủy được bất cứ lúc nào (nút đổi thành "Dừng").
9. Đang tạo bản chính hoặc hàng đợi (T1) đang dùng engine: tắt nút và nêu lý do ngắn.
10. (Tùy chọn) Hiện thời gian tạo mẫu để ước lượng thời gian tạo cả bài trên máy.

**Kỹ thuật:** dùng cùng khóa truy cập engine như tạo thật (không chạy song song); trạng thái riêng hoặc cờ phân biệt để không làm nhấp nháy `SynthesisState` của bản chính; văn bản trống thì vô hiệu hóa nút.

**Nghiệm thu**
- [ ] Nghe thử đúng văn bản người dùng nhập, không phải câu mẫu cố định.
- [ ] Từ điển phát âm và thẻ có tác dụng trong bản nghe thử.
- [ ] Không tạo mục mới trong Thư viện.
- [ ] Hủy dừng ngay và giải phóng engine; lặp lại với cùng văn bản dùng cache, phát gần như ngay.

### S3. Preset giọng đọc

**Hiện trạng:** `TtsSynthesisParams` có nhiều trường (`speed`, `volume`, `pauseMs`, `noiseScale`, `noiseScaleW`, `speakerId`, `steps`, `cfg`, `sway`, `vieNeuDialect`, `seed`, các trường `turbo*`, `streamWhileGenerating`, `normalizeLoudness`). `SettingsRepository` đã có mẫu lưu danh sách JSON trong DataStore (`PRONUNCIATION_RULES`). `CloneTuningPreset` là khái niệm riêng cho nhân bản giọng; `voicePresetKey` là giọng có sẵn của engine. Hai thứ này **không dùng chung** với preset mới.

**Dữ liệu**
```kotlin
@Serializable
data class SpeechPreset(
  val id: String,
  val name: String,
  val params: TtsSynthesisParams,
  val voiceId: String? = null,      // null = chỉ áp thông số, giữ giọng hiện tại
  val isBuiltIn: Boolean = false,
  val isHidden: Boolean = false,    // preset mặc định bị ẩn có thể khôi phục
  val createdAtEpochMs: Long = 0L,
)
```
Lưu DataStore, khóa `speech_presets_json`, đọc an toàn bằng `runCatching`. Preset mặc định (giá trị **khởi điểm**, phải nghe thử và chỉnh trên máy thật trước khi chốt):

| Preset | Hướng điều chỉnh |
|---|---|
| Đọc truyện | Tốc độ hơi chậm, nghỉ giữa câu dài hơn, biểu cảm cao hơn |
| Tin tức | Tốc độ vừa nhanh, nghỉ ngắn, biểu cảm thấp và ổn định |
| Học tập | Tốc độ chậm, nghỉ dài, biểu cảm thấp để nghe rõ từng ý |

**Yêu cầu**
1. Hàng chip ngang cuộn được trong Studio (preset + nút "+"), nằm gần hàng tóm tắt giọng, không thêm thẻ chiếm chiều cao.
2. Chọn chip → áp thông số ngay. Preset có `voiceId` mà giọng chưa cài: chỉ áp thông số, nhắc nhẹ kèm lối tắt tải model.
3. Chỉnh tay sau khi chọn: chip chuyển trạng thái "đã chỉnh" với **Lưu mới** và **Cập nhật preset này** (preset mặc định chỉ có Lưu mới).
4. Nhấn giữ chip: đổi tên, xóa; preset mặc định chỉ Ẩn, có "Khôi phục preset mặc định".
5. Preset lưu toàn bộ `TtsSynthesisParams`; engine không hỗ trợ trường nào thì bỏ qua, không báo lỗi.
6. Tên không trống, không trùng (không phân biệt hoa thường).
7. Preset **không lưu thẻ**; thẻ thuộc về văn bản.
8. Giai đoạn sau: dùng preset trong Dialogue Script.

**Nghiệm thu**
- [ ] Cài mới: có sẵn 3 preset mặc định, chọn được ngay.
- [ ] Đổi engine rồi chọn preset: không crash, trường không hỗ trợ bị bỏ qua.
- [ ] Dữ liệu còn sau khi tắt mở app; JSON hỏng không làm mất cài đặt khác.
- [ ] Đổi ngôn ngữ giao diện không đổi tên preset do người dùng đặt; tên preset mặc định dịch theo tài nguyên chuỗi.

---

## 7. T — Tạo và xuất

### T1. Hàng đợi và tạo giọng nền

**Hiện trạng:** tạo giọng chạy qua `StudioViewModel.generateSpeech(...)` và `NativeInferenceExecutor` (một engine, truy cập tuần tự có khóa). Đã có `SynthesisCompletionNotifier`. Hàng đợi hiện chỉ có ở **trình phát** (`queueSize`, `queueIndex`), không phải hàng đợi **tạo**.

**Dữ liệu**
```kotlin
enum class SynthesisJobStatus { QUEUED, RUNNING, DONE, FAILED, CANCELED }

data class SynthesisJob(
  val id: String,
  val title: String,              // 40 ký tự đầu hoặc tiêu đề chương
  val text: String,               // bản chụp văn bản lúc thêm vào hàng đợi
  val voiceId: String,            // bản chụp giọng
  val params: TtsSynthesisParams, // bản chụp thông số
  val status: SynthesisJobStatus,
  val progress: Float?,
  val outputPath: String?,
  val errorMessage: String?,
  val recoverableAction: String?, // tái dùng "open_models" / "configure_online"
  val createdAtEpochMs: Long,
)
```
Mỗi job **chụp lại** giọng và thông số; đổi giọng sau đó không ảnh hưởng job đã xếp. Lưu bền cùng nơi lưu dữ liệu Thư viện; job đang `RUNNING` khi tiến trình chết được đánh dấu lại thành `QUEUED` hoặc `FAILED` khi mở lại (chọn một cách, ghi rõ trong code).

**Yêu cầu**
1. Nút "Tạo giọng nói" có hành động phụ **"Thêm vào hàng đợi"** (nút tách hoặc menu).
2. Khi có job, Studio hiện chip gọn, ví dụ "Đang tạo 2/5"; chạm mở bottom sheet danh sách job.
3. Mỗi job: tên, trạng thái, tiến trình; hành động Hủy / Thử lại / Xóa khỏi danh sách; job xong có "Mở trong Thư viện".
4. Chạy **tuần tự** theo thứ tự thêm vào; kéo-thả đổi thứ tự để giai đoạn sau.
5. **Tách nhiều mục:** khi dán văn bản dài, đề xuất "Tách thành nhiều mục" theo dòng trống hoặc tiêu đề chương, xem trước số mục và tên từng mục.
6. Kết quả mỗi job tự vào Thư viện như hiện nay.
7. Thông báo: một thông báo tiến trình khi chạy; xong cả hàng đợi gửi **một** thông báo gộp ("Đã tạo xong 5 mục").
8. Job lỗi không chặn job sau; lỗi thiếu model hoặc thiếu cấu hình Online hiện nút hành động (cơ chế `recoverableAction` có sẵn).
9. (Tùy chọn) "Chỉ khi đang sạc" cho hàng đợi dài.

**Kỹ thuật**
- Phải tiếp tục khi app ra nền hoặc tắt màn hình: cần foreground service cho việc tạo (hoặc mở rộng service của D3) với `foregroundServiceType` phù hợp. Android 14 trở lên bắt buộc khai báo loại; Android 15 có giới hạn thời gian cho một số loại service nền, nên phải xử lý `onTimeout` (lưu trạng thái, báo người dùng mở lại để tiếp tục). Kiểm tra lại tài liệu Android hiện hành khi triển khai.
- Chuyển điều phối sang lớp riêng (ví dụ `SynthesisQueueManager` trong `core:data`) sống độc lập với màn hình, **dùng chung mẫu service/controller với D3**.
- Một job dùng engine tại một thời điểm; tạo bình thường trên Studio khi hàng đợi đang chạy phải được xếp vào hàng đợi hoặc từ chối rõ ràng.
- Hủy job đang chạy gọi được `cancelCurrent()` hiện có.

**Nghiệm thu**
- [ ] Thêm 5 mục, thoát app, mở lại: tiếp tục hoặc báo trạng thái rõ ràng.
- [ ] Hủy giữa chừng một job không treo các job sau.
- [ ] Đổi giọng ở Studio sau khi xếp hàng không đổi giọng của job đã xếp.
- [ ] Một thông báo gộp khi hoàn tất cả hàng đợi; không có hai job chạy engine cùng lúc.

### T2. Chia sẻ nhanh

**Hiện trạng:** Studio có `onShare` dùng `FileProvider` và `ACTION_SEND`; Thư viện có `shareItem` nhưng **gán cứng `type = "audio/wav"`**. Đã có `WavToM4aConverter` và `AudioExportFormat` (WAV, M4A, SRT) kèm MIME đúng; `file_paths.xml` khai báo `audio_library` và `audio_cache`.

**Yêu cầu**
1. Nút **Chia sẻ** là hành động nổi bật trong trình phát Studio sau khi tạo xong.
2. Mặc định chia sẻ **M4A** (nhẹ hơn nhiều so với WAV); chuyển đổi theo yêu cầu vào cache, dùng lại nếu đã có bản chuyển đổi.
3. Chạm giữ hoặc mở rộng nút để chọn **định dạng** (M4A mặc định, WAV) và **kèm phụ đề SRT** (chỉ khi có dữ liệu SRT).
4. Dùng MIME theo `AudioExportFormat`, không gán cứng `audio/wav`; sửa cả `shareItem` ở Thư viện.
5. Hiện dung lượng ước tính trước khi chia sẻ; vượt ngưỡng cảnh báo (đề xuất 25 MB, đặt trong code) thì gợi ý dùng M4A hoặc cắt ngắn.
6. Thư viện: chọn nhiều mục rồi chia sẻ (`ACTION_SEND_MULTIPLE`).
7. Không tích hợp SDK riêng của ứng dụng nhắn tin nào; dùng bảng chia sẻ hệ thống.
8. Lỗi (file không còn, chuyển đổi thất bại): snackbar rõ ràng; chuyển M4A thất bại thì đề nghị chia sẻ WAV.

**Kỹ thuật:** chuyển đổi M4A chạy ngoài luồng giao diện, có chỉ báo tiến trình ngắn; dọn cache chuyển đổi theo chính sách rõ ràng; cấp quyền đọc URI (`FLAG_GRANT_READ_URI_PERMISSION`) như hiện nay.

**Nghiệm thu**
- [ ] Mục dài vài phút chia sẻ bằng M4A nhỏ hơn rõ rệt so với WAV; ứng dụng nhận mở/phát được.
- [ ] Chia sẻ nhiều mục từ Thư viện hoạt động; MIME đúng với định dạng thực của từng file.
- [ ] Không còn chỗ nào gán cứng MIME `audio/wav` cho file không phải WAV.

---

## 8. Kiểm thử

**Unit test (JVM)**
- Hàm chèn thẻ (S1.1): con trỏ đầu/giữa/cuối, có và không có vùng chọn, thẻ đơn và thẻ bao quanh, khoảng trắng và dấu câu liền kề, ký tự tiếng Việt có dấu, vượt giới hạn độ dài.
- Bộ phân tích thẻ nghỉ: mốc mới và giá trị tùy chỉnh; ngoài 50 ms–10 s bị giới hạn đúng.
- Chuẩn hóa `[đọc từng số]`, `[đánh vần]`: số điện thoại, mã, viết tắt, thẻ lồng hoặc thiếu thẻ đóng (không crash, gỡ thẻ sạch); gỡ thẻ không hỗ trợ theo engine.
- `SpeechPreset`: tuần tự hóa, JSON hỏng, tên trùng, áp lên engine không hỗ trợ trường.
- `SynthesisQueueManager`: chuyển trạng thái QUEUED → RUNNING → DONE/FAILED/CANCELED, hủy, lỗi một job không chặn job sau, khôi phục sau khi tiến trình chết.
- Trích xuất EPUB (D1): mục lục EPUB 2 và 3, thiếu mục lục, chương rỗng, không bìa; nạp JSON `DocumentSession` bản cũ.
- Ước lượng mốc câu (D4-D): tổng thời lượng các câu bằng thời lượng chunk, câu rỗng, câu rất ngắn.
- Chọn nội dung nghe thử (S2): ưu tiên vùng chọn, cắt ở ranh giới câu, văn bản rất ngắn hoặc không dấu câu.

**Kiểm thử trên máy thật** (máy tầm trung, ví dụ Snapdragon 778G đã dùng làm mốc trong dự án)
- Phát nền 30 phút khi tắt màn hình; nút khóa màn hình và tai nghe Bluetooth; cuộc gọi đến; rút tai nghe.
- Cuộn tài liệu hơn 2.000 chunk; hàng đợi 5 mục khi tắt màn hình; đo thời gian nghe thử.
- Chèn thẻ với Gboard và ít nhất một bàn phím khác; vùng chọn dài; văn bản hàng nghìn ký tự.
- Nghe thử từng thẻ cảm xúc ở Turbo và Nano; Piper/Kokoro với văn bản có thẻ cảm xúc.
- Chia sẻ sang ít nhất hai ứng dụng nhắn tin.

---

## 9. Thay đổi dùng chung

### 9.1 Dữ liệu và module
| Hạng mục | Nội dung |
|---|---|
| Module | Cân nhắc tách `feature:reader` khỏi `feature:studio` khi làm D2–D4 (phần đọc đã lớn: Document Reader hơn 600 dòng, thẻ đọc, trích xuất, phiên tài liệu) |
| `StudioViewModel` | Chuyển logic đọc tài liệu và hẹn giờ ngủ sang `ReaderViewModel` và `ReaderPlaybackController`; chuyển điều phối tạo giọng nền sang `SynthesisQueueManager` |
| Quan hệ giữa các hạng mục | Job hàng đợi (T1) chụp lại preset đang dùng (S3); nghe thử (S2) đi qua cùng bộ phân tích thẻ (S1); D5 dùng S3; D6 dùng T1 |

### 9.2 Quy tắc dùng chung
- **Xin quyền thông báo:** không xin khi mở app; xin đúng lúc người dùng lần đầu bật phát nền (D3) hoặc thêm job vào hàng đợi (T1).
- **Chuỗi giao diện (VI/EN):** thêm đồng thời cho tab Đọc, kệ sách, mục lục chương, thông báo media, hàng đợi, chip thẻ nhanh và preset.
- **Đa ngôn ngữ cho dữ liệu người dùng:** tên preset hoặc tên sách do người dùng đặt không bị dịch khi đổi ngôn ngữ giao diện; tên mặc định dịch theo tài nguyên chuỗi.

### 9.3 Tài liệu cần cập nhật
- Spec UI/UX gốc, mục 2 (điều hướng): từ "2 khu vực chính" thành 4 tab (Studio, Đọc, Thư viện/Âm thanh, Cài đặt); thêm mô tả tab Đọc, kệ sách và thanh thẻ nhanh.
- Spec UI/UX gốc, mục 5.5 (Cài đặt): thêm nhóm "Giọng đọc và model" thay cho tab Models.

---

## 10. Rủi ro

- Tách điều phối đọc khỏi `StudioViewModel` (D3) là thay đổi lớn, dễ làm hỏng prefetch gapless và hẹn giờ ngủ hiện có; cần test hồi quy trước khi gỡ code cũ.
- Đọc cả cuốn sách bằng model trên máy khi tắt màn hình có thể gây nóng và hao pin; cần đo trên máy thật và có cơ chế giảm tải.
- Phân tích EPUB rất đa dạng (mục lục thiếu hoặc sai, chương rỗng, định dạng lạ); cần bộ EPUB mẫu để kiểm thử.
- Chuyển ô nhập sang `TextFieldValue` (S1.1) có thể gây lỗi đồng bộ với văn bản từ ViewModel; cần test hồi quy các luồng nhập tài liệu, chia sẻ và bản nháp.
- Thẻ cảm xúc của model là **thử nghiệm**, chất lượng có thể không ổn định; không hứa hẹn quá mức trong giao diện.
- Thẻ tự định nghĩa (đọc từng số, tốc độ) làm bộ phân tích văn bản phức tạp hơn; cần thống nhất cú pháp để không xung đột với thẻ nghỉ và thẻ vai trong hội thoại.
- Hai hạng mục cần nền service/controller (D3, T1) có thể bị thiết kế trùng lặp nếu làm tách rời.

---

## 11. Câu hỏi mở

1. Tên hiển thị cuối cùng của tab thứ ba: "Thư viện" hay "Âm thanh"?
2. Khi đọc sách: bỏ qua tự động các mục không phải nội dung (mục lục, bản quyền), hay luôn đọc hết và để người dùng tự nhảy?
3. Tách `feature:reader` thành module riêng ngay từ D2, hay sau khi hoàn tất D4?
4. Hành vi mặc định khi bị ứng dụng khác gián đoạn: tự tiếp tục hay chờ người dùng bấm?
5. Hàng đợi (T1): bottom sheet trong Studio (đề xuất) hay màn hình riêng? Job đang chạy khi app bị đóng: tự chạy lại từ đầu job hay đánh dấu lỗi chờ thử lại?
6. Ngưỡng cảnh báo dung lượng khi chia sẻ (T2): giữ 25 MB hay đặt theo ứng dụng nhận?
7. Preset (S3): gắn kèm giọng mặc định hay luôn chỉ áp thông số?
8. Thẻ nhanh: vùng chọn + thẻ đơn nên chèn sau (đề xuất) hay thay thế, có cho cấu hình không? Cú pháp thẻ do app định nghĩa dùng tiếng Việt, tiếng Anh hay cả hai? Có làm thẻ đổi tốc độ từng đoạn (S1.4) trong đợt đầu không? Tô màu thẻ (S1.5) bật mặc định hay để người dùng tự bật?
9. Tô sáng cấp câu (D4-D) có đáng làm khi mốc thời gian chỉ là ước lượng?
