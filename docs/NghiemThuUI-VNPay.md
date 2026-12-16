# Kiểm tra giao diện và VNPay ngày 12/12/2026

Spring Boot đã đóng gói thành công. 113 bài kiểm thử nội bộ đạt, bài kiểm tra cổng ngoài chỉ chạy khi bật riêng. CSDL chạy kiểm thử là HTTTBENHVIEN_SPRING_TEST. Ứng dụng cổng 8081 dùng HTTTBENHVIEN.

## Phạm vi trình duyệt

- Edge đã mở 140 mẫu HTML do MockMvc dựng ở 1440 × 950 và 390 × 844. Mỗi kích thước thử 14 lượt chọn tab, 8 lượt mở hộp thoại và kiểm tra tính hợp lệ của 253 biểu mẫu. Có 41 biểu mẫu chưa hợp lệ với dữ liệu ban đầu. Chưa kiểm tra thủ công từng trường của 41 biểu mẫu.
- Đã kích hoạt sự kiện ở 177 trường trên máy tính và 175 trên điện thoại. Không ghi nhận ngoại lệ JavaScript hoặc thiếu tệp JS/CSS nội bộ trong các lượt này.
- Đã kiểm tra tìm kiếm tại tiếp đón, xét nghiệm, nhà thuốc, thu ngân. Ở quầy thu ngân đã thử nhập bảo hiểm, giảm giá, đổi phương thức, nhấn hai lần và mở lại. Tại bàn khám đã thử mở lại QR, yêu cầu lỗi, hủy yêu cầu đang chờ và thử lại.
- Trình duyệt dùng phản hồi AJAX mô phỏng, chặn gửi biểu mẫu và chặn tài nguyên bên ngoài. Các bài MockMvc riêng kiểm tra dữ liệu, phân quyền, giải mã PNG và phản hồi thanh toán. Chưa xác nhận mọi tổ hợp nhập liệu, in trên thiết bị thật hoặc từng điểm ảnh so với ASP.NET.

## Chạy lại

Tại thư mục Spring với môi trường kiểm thử SQL Server đã cấu hình, chạy `./mvnw.cmd "-Dbrowser.fixtures=true" clean test`. Dùng Edge với hồ sơ tạm riêng và cổng gỡ lỗi chỉ trên loopback. Đặt EDGE_TEST_PORT bằng số cổng của hồ sơ đó, dùng Node có WebSocket tích hợp.

```
node src/test/browser/ui.mjs
node src/test/browser/ui.mjs --mobile
node src/test/browser/ui.mjs --payment
```

Đóng hồ sơ tạm rồi chạy `./mvnw.cmd clean package` để dọn HTML thử và đóng gói.

## Phần chưa nghiệm thu

Chạy riêng VnPaySandboxTest với CHECK_VNPAY_SANDBOX=true và hai biến môi trường VNPAY_TMN_CODE, VNPAY_HASH_SECRET của Sandbox. Không đưa khóa vào mã nguồn. Yêu cầu 10.000 đồng dùng mã TEST ngẫu nhiên không gắn với hóa đơn. VNPay Sandbox trả mã 71, website chưa được duyệt. Chưa phát sinh thanh toán. Cần merchant được duyệt và địa chỉ HTTPS để VNPay gọi /Admin/CashierWorkspace/PaymentNotificationVnpay. Sau khi cấu hình cần kiểm tra thành công, hủy, trả về trình duyệt và đối chiếu IPN với hóa đơn thử. Không dùng hóa đơn thật cho thử nghiệm Sandbox.
