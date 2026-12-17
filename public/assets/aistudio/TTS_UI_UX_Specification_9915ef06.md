# ĐẶC TẢ GIAO DIỆN & TRẢI NGHIỆM NGƯỜI DÙNG
## Ứng dụng Text-to-Speech Offline & Online

## 1. Định hướng sản phẩm

Ứng dụng chuyển văn bản thành giọng nói, hỗ trợ cả xử lý ngoại tuyến (Offline) và trực tuyến (Online). Giao diện tập trung vào việc nhập văn bản, chọn giọng đọc, tạo âm thanh và quản lý các tệp đã tạo.

Định hướng thiết kế: **Human UI / Minimal Utility** — cảm giác như một công cụ hữu ích, gọn gàng và dễ sử dụng hằng ngày; không mang phong cách dashboard AI.

- Ưu tiên không gian nhập văn bản rộng và thoáng.
- Chỉ có hai khu vực chính: **Studio** và **Thư viện**.
- Các chức năng phụ mở dưới dạng bottom sheet, hộp thoại hoặc màn hình con.
- Điều khiển giọng đọc có thể thu gọn để nhường diện tích cho nội dung.
- Không sử dụng nhãn AI, hiệu ứng phát sáng, gradient tím-xanh hoặc glassmorphism làm điểm nhấn.

## 2. Cấu trúc điều hướng

### Hai khu vực chính

1. **Studio** — màn hình làm việc chính, nơi nhập văn bản và tạo giọng nói.
2. **Thư viện** — nơi quản lý các âm thanh đã tạo.

Các trang chọn giọng, quản lý model, cấu hình dịch vụ và cài đặt là màn hình phụ; không tạo thêm mục điều hướng chính.

---

## 3. Màn hình Studio

Đây là màn hình được ưu tiên thiết kế và tối ưu không gian.

### 3.1. Thanh trên cùng

- Tiêu đề: **Studio**.
- Bộ chuyển chế độ **Offline / Online** hiển thị rõ ràng, dễ thao tác.
- Nút cài đặt ở góc trên.
- Khi đổi chế độ, giữ nguyên văn bản đang nhập và nội dung công việc hiện tại.

### 3.2. Khu vực nhập văn bản

- Chiếm phần lớn diện tích màn hình.
- Có chiều cao linh hoạt, mở rộng theo nội dung và cho phép cuộn độc lập khi văn bản dài.
- Placeholder ngắn, hướng dẫn người dùng nhập hoặc dán văn bản.
- Hiển thị số từ hoặc số ký tự ở vị trí phụ, không gây mất tập trung.
- Hỗ trợ dán, chọn, sao chép và xóa văn bản.
- Có nút xóa nội dung; nếu nội dung chưa được lưu thì cần xác nhận trước khi xóa.
- Tự động lưu bản nháp.
- Không tự bật bàn phím khi người dùng chỉ mở Studio để nghe hoặc xem kết quả. Chỉ lấy tiêu điểm nhập khi người dùng chạm vào vùng văn bản hoặc chủ động tạo nội dung mới.

### 3.3. Chọn giọng đọc

Một hàng điều khiển gọn bên dưới hoặc phía trên vùng văn bản:

- Hiển thị tên giọng đang chọn.
- Hiển thị ngôn ngữ và nhãn Offline/Online.
- Chạm vào hàng này để mở **Bộ chọn giọng đọc** dạng bottom sheet.
- Không chiếm nhiều chiều cao của màn hình Studio.

### 3.4. Điều khiển giọng đọc

- Mặc định thu gọn.
- Có nút mở rộng/thu gọn rõ ràng.
- Khi mở rộng, hiển thị các điều chỉnh mà giọng hoặc engine hiện tại hỗ trợ:
  - Tốc độ đọc.
  - Cao độ.
  - Khoảng nghỉ.
  - Phong cách hoặc cảm xúc, nếu được hỗ trợ.
- Giá trị hiện tại phải được hiển thị cạnh thanh trượt hoặc nút điều chỉnh.
- Thay đổi có thể được nghe thử trước khi tạo toàn bộ âm thanh.
- Không hiển thị các tùy chọn không được engine hiện tại hỗ trợ.

### 3.5. Nút tạo âm thanh

- Nút **Tạo giọng nói** đặt ở khu vực dưới cùng, dễ tiếp cận bằng một tay.
- Trạng thái bình thường: hiển thị rõ hành động chính.
- Khi đang xử lý: đổi trạng thái nút, hiển thị tiến trình và nút hủy nếu engine hỗ trợ.
- Không khóa toàn bộ giao diện trong lúc tạo âm thanh; người dùng vẫn có thể xem nội dung và thực hiện các thao tác không xung đột.

### 3.6. Trình phát kết quả

Sau khi tạo thành công, hiển thị trình phát ngay trong Studio:

- Nút phát/tạm dừng.
- Thanh tiến trình và khả năng tua.
- Thời lượng hiện tại và tổng thời lượng.
- Tên hoặc thông tin giọng đọc đã sử dụng.
- Các hành động: tải/lưu tệp, chia sẻ, tạo lại.
- Có thể dùng waveform nếu giúp quan sát âm thanh tốt hơn; không bắt buộc.
- Khi tạo bản mới, không làm mất bản trước nếu bản trước chưa được lưu hoặc người dùng chưa xác nhận thay thế.

---

## 4. Màn hình Thư viện

Hiển thị danh sách các tệp âm thanh đã tạo.

### Thông tin trên mỗi mục

- Tên tệp hoặc tên nội dung.
- Thời lượng.
- Ngày tạo.
- Giọng đọc và ngôn ngữ.
- Nguồn tạo: Offline hoặc Online.
- Dung lượng tệp nếu có.

### Thao tác

- Chạm để mở trình phát.
- Tìm kiếm theo tên.
- Sắp xếp theo ngày tạo, tên hoặc thời lượng.
- Lọc theo Offline/Online hoặc ngôn ngữ.
- Đổi tên, chia sẻ, xuất tệp và xóa.
- Nhấn giữ để vào chế độ chọn nhiều mục.
- Khi có mục được chọn, hiển thị thanh thao tác hàng loạt.
- Xác nhận trước khi xóa nhiều tệp; hỗ trợ hoàn tác nếu có thể.

### Trạng thái thư viện trống

Hiển thị lời nhắc ngắn rằng chưa có âm thanh nào và một nút đưa người dùng về Studio để tạo nội dung đầu tiên.

---

## 5. Các màn hình phụ và bottom sheet

### 5.1. Bộ chọn giọng đọc

- Danh sách giọng đọc có tìm kiếm.
- Bộ lọc theo ngôn ngữ và nguồn Offline/Online.
- Mỗi giọng hiển thị tên, ngôn ngữ, giới tính/đặc điểm giọng nếu dữ liệu có sẵn, và trạng thái khả dụng.
- Có nút nghe thử.
- Có thể đánh dấu yêu thích.
- Giọng Offline chưa có model cần hiển thị trạng thái và lối tắt đến tải model.
- Giọng Online chưa cấu hình dịch vụ cần hiển thị hướng dẫn cấu hình phù hợp.

### 5.2. Bảng điều chỉnh giọng đọc

- Có thể mở từ Studio.
- Nhóm các điều chỉnh tốc độ, cao độ, khoảng nghỉ và phong cách.
- Chỉ hiển thị tính năng được giọng hiện tại hỗ trợ.
- Có nút nghe thử và đặt lại mặc định.

### 5.3. Quản lý model Offline

Danh sách model theo ngôn ngữ hoặc nhóm giọng, gồm:

- Tên model và ngôn ngữ.
- Dung lượng tải xuống và dung lượng sau cài đặt.
- Trạng thái: chưa tải, đang tải, tạm dừng, đã cài đặt, lỗi.
- Hành động tải, tạm dừng, tiếp tục, hủy và xóa.
- Trong lúc tải, hiển thị dung lượng đã tải/tổng dung lượng và tốc độ nếu có.
- Sau khi tải xong, hiển thị trạng thái xác minh và cài đặt trước khi báo hoàn tất.

### 5.4. Cấu hình dịch vụ Online

- Danh sách dịch vụ hoặc nhà cung cấp được hỗ trợ.
- Trạng thái kết nối/cấu hình.
- Khu vực nhập thông tin xác thực.
- Thông tin bí mật phải được che mặc định; có thao tác hiện/ẩn có chủ đích.
- Có trạng thái kiểm tra kết nối thành công hoặc thất bại và hướng xử lý rõ ràng.

### 5.5. Cài đặt

Chia thành các nhóm dễ quét, không dồn thành một danh sách dài.

**Giao diện**
- Chủ đề: Sáng, Tối, Theo hệ thống.
- Ngôn ngữ ứng dụng.

**Âm thanh và tệp**
- Thư mục lưu đầu ra.
- Định dạng âm thanh nếu có hỗ trợ.
- Tùy chọn phát lại.

**Trải nghiệm**
- Tự động lưu bản nháp.
- Rung phản hồi.
- Tùy chọn giảm chuyển động nếu thiết bị/hệ thống có thiết lập phù hợp.

**Giới thiệu**
- Hiển thị tên: **Nguyen Thanh An+**.
- Có mô tả ngắn về ứng dụng: công cụ chuyển văn bản thành giọng nói, hỗ trợ cả Offline và Online, cho phép chọn giọng đọc, tùy chỉnh cách đọc, tạo và quản lý tệp âm thanh.
- Trình bày tối giản, không biến trang giới thiệu thành trang quảng cáo.

---

## 6. Đa ngôn ngữ

Ứng dụng hỗ trợ nhiều ngôn ngữ giao diện.

- Mặc định sử dụng ngôn ngữ hệ thống của thiết bị nếu ứng dụng có bản dịch tương ứng.
- Nếu ngôn ngữ hệ thống không được ứng dụng hỗ trợ, tự động sử dụng **English**.
- Trong Cài đặt, người dùng có thể chủ động chọn ngôn ngữ ứng dụng.
- Có lựa chọn **Theo hệ thống** để quay lại cơ chế tự động.
- Việc đổi ngôn ngữ phải cập nhật toàn bộ giao diện, bao gồm tiêu đề, nút, thông báo, trạng thái rỗng, lỗi và hộp thoại.
- Không trộn nhiều ngôn ngữ trong cùng một màn hình, ngoại trừ tên riêng, tên giọng đọc hoặc nội dung do người dùng nhập.
- Nội dung người dùng đã nhập và tên tệp không được tự động dịch hoặc thay đổi khi đổi ngôn ngữ giao diện.

---

## 7. Hệ thống giao diện

### 7.1. Phong cách

- Nền trung tính, bề mặt rõ ràng, độ tương phản tốt.
- Ưu tiên bố cục phẳng và danh sách; tránh lồng quá nhiều thẻ.
- Bo góc vừa phải, không bo tròn mọi thành phần.
- Icon đơn giản, nhất quán.
- Dùng màu nhấn có tiết chế cho hành động chính và trạng thái cần chú ý.

### 7.2. Bảng màu tham khảo

| Vai trò | Màu |
|---|---|
| Nền sáng | `#FAFAF7` |
| Bề mặt sáng | `#FFFFFF` |
| Màu chính | `#527A62` |
| Màu chính khi nhấn | `#3F624D` |
| Chữ chính | `#252925` |
| Chữ phụ | `#777D77` |
| Đường viền | `#E6E8E2` |
| Thành công | `#43845C` |
| Cảnh báo | `#C58A36` |
| Lỗi | `#C6534B` |

### 7.3. Ba chế độ giao diện

- **Sáng:** nền sáng trung tính, bề mặt trắng, chữ tối.
- **Tối:** nền tối và các lớp bề mặt tối được thiết kế riêng; không chỉ đảo ngược màu của giao diện sáng.
- **Theo hệ thống:** tự động chuyển giữa Sáng và Tối theo giao diện hệ điều hành.

Khi đổi chủ đề, giao diện cập nhật nhất quán trên mọi màn hình và thành phần phụ.

### 7.4. Chữ và khoảng cách

- Sử dụng kiểu chữ hệ thống dễ đọc.
- Tiêu đề màn hình: khoảng 22–24sp.
- Tiêu đề nhóm: khoảng 16–18sp.
- Nội dung: khoảng 14–16sp.
- Chú thích: khoảng 12–13sp.
- Dùng thang khoảng cách nhất quán theo bội số 4dp.
- Các vùng chạm quan trọng nên đạt tối thiểu 48dp.

---

## 8. Phản hồi tương tác và chuyển động

- Nút, hàng danh sách và mục chọn có trạng thái nhấn rõ ràng.
- Dùng ripple hoặc phản hồi tương đương, không để thao tác trông như không có tác dụng.
- Bottom sheet trượt lên/xuống tự nhiên.
- Các nhóm điều khiển thu gọn/mở rộng có chuyển động ngắn.
- Thanh trượt cập nhật giá trị trong lúc kéo.
- Rung nhẹ khi chọn hoặc hoàn thành thao tác quan trọng; không rung khi gõ văn bản hoặc trong suốt quá trình xử lý liên tục.
- Cho phép tắt rung.
- Tránh hiệu ứng nảy, phóng đại hoặc chuyển động trang trí quá mức; tôn trọng tùy chọn giảm chuyển động của hệ thống.

Thời lượng tham khảo:
- Nhấn nút: 120–180ms.
- Mở/đóng nhóm điều khiển: 180–240ms.
- Bottom sheet: 220–280ms.
- Chuyển màn hình: 200–280ms.
- Snackbar: 150–200ms.

---

## 9. Trạng thái tải, xử lý và lỗi

### Tạo giọng nói

Các trạng thái cần thể hiện rõ:
- Sẵn sàng.
- Đang chuẩn bị.
- Đang xử lý.
- Đang hoàn tất.
- Thành công.
- Thất bại.
- Đã hủy.

Chỉ hiển thị phần trăm khi engine cung cấp tiến độ thực. Nếu không có dữ liệu tiến độ, dùng chỉ báo đang xử lý không xác định; không tạo phần trăm giả.

### Tải model

- Hiển thị tiến độ thực, dung lượng đã tải và tổng dung lượng.
- Có tạm dừng, tiếp tục và hủy khi phù hợp.
- Phân biệt rõ tải xuống, xác minh và cài đặt.

### Trình phát

Chỉ hiển thị trạng thái tải ở khu vực trình phát, không phủ loading toàn màn hình khi không cần thiết.

### Thông báo lỗi

Thông báo cần nói rõ vấn đề và bước tiếp theo có thể thực hiện, ví dụ:
- Chưa có model Offline: mở quản lý model.
- Mất kết nối mạng: kiểm tra kết nối hoặc chuyển sang Offline nếu có giọng phù hợp.
- Không đủ dung lượng: giải phóng bộ nhớ hoặc chọn vị trí lưu khác.
- Dịch vụ Online lỗi: kiểm tra cấu hình hoặc thử kết nối lại.
- Không thể lưu tệp: hiển thị nguyên nhân nếu xác định được và hướng xử lý.

Dùng snackbar cho các kết quả ngắn như đã lưu bản nháp, đã sao chép hoặc đã đổi tên. Với thao tác xóa, ưu tiên cung cấp hoàn tác nếu có thể.

---

## 10. Khả năng tiếp cận và thích ứng màn hình

- Đảm bảo độ tương phản giữa chữ và nền.
- Không dùng màu sắc làm tín hiệu duy nhất cho trạng thái; kết hợp nhãn hoặc biểu tượng.
- Hỗ trợ cỡ chữ hệ thống và nội dung dài.
- Vùng chạm đủ lớn, khoảng cách giữa các nút hợp lý.
- Bố cục thích ứng với màn hình nhỏ và lớn; trên màn hình rộng có thể tăng chiều rộng vùng nội dung nhưng vẫn giữ giới hạn đọc thoải mái.
- Vùng nhập văn bản phải tiếp tục dễ sử dụng khi bàn phím xuất hiện.
- Các bottom sheet và hộp thoại không được che mất hành động chính hoặc nội dung cần thiết.

## 11. Các thành phần giao diện dùng chung

- Thanh tiêu đề màn hình.
- Bộ chuyển Offline/Online.
- Hàng chọn giọng đọc.
- Vùng nhập văn bản.
- Nhóm điều khiển giọng đọc có thể thu gọn.
- Nút hành động chính và phụ.
- Trình phát âm thanh.
- Thanh tiến trình và trạng thái xử lý.
- Mục âm thanh trong thư viện.
- Mục model Offline.
- Ô tìm kiếm, bộ lọc và sắp xếp.
- Bottom sheet chọn giọng/cài đặt nhanh.
- Hộp thoại xác nhận.
- Snackbar và trạng thái rỗng/lỗi.

---

## 12. Nguyên tắc hoàn thiện trải nghiệm

1. Studio luôn là trọng tâm; vùng nhập văn bản phải rộng và thoáng.
2. Điều khiển giọng đọc mặc định thu gọn, chỉ mở khi người dùng cần.
3. Chỉ giữ hai khu vực điều hướng chính: Studio và Thư viện.
4. Không làm mất văn bản hoặc bản nháp khi đổi chế độ, chọn giọng hay mở cài đặt.
5. Ngôn ngữ mặc định theo hệ thống; nếu không hỗ trợ thì dùng English.
6. Chủ đề có đủ Sáng, Tối và Theo hệ thống.
7. Giao diện ưu tiên rõ ràng, nhanh, ít trang trí và không mang cảm giác một dashboard AI.
