# Giai đoạn 4 · Tiếp đón, cấp cứu, khám bệnh, chỉ định và kê đơn

Nhánh `codex/repository-dto-phase-4` kế thừa giai đoạn 3 tại `f66944e`. Dùng `git diff f66944e...HEAD --stat` để đối chiếu riêng giai đoạn này. Bản tách lớp không yêu cầu thay đổi CSDL đang sử dụng hay nhập lại BACPAC.

## Tra cứu theo luồng

| Luồng | Lớp xử lý | Repository | DTO chính |
| --- | --- | --- | --- |
| Tiếp đón, xác nhận lịch và tiếp nhận trực tiếp | ReceptionService | ReceptionRepository | WalkInRequest, ReceptionBoard |
| Phân loại cấp cứu, xác minh, theo dõi sinh hiệu và chuyển viện | EmergencyVisitService | EmergencyVisitRepository | EmergencyRequest, EmergencyIdentity, EmergencyDoctor, VitalObservation |
| Hàng đợi và khám bệnh | DoctorVisitService | DoctorVisitRepository | DoctorQueue |
| Lưu khám, chỉ định, kê thuốc và chốt phí tại phòng khám | DoctorBilling | DoctorBillingRepository | MedicalRecordRequest, VitalSignsRequest, ClinicalPrescription |
| Quản lý bệnh án | MedicalRecordService | MedicalRecordRepository | MedicalRecordRequest, MedicalRecordRow, ClinicalOption |
| Danh sách và chi tiết chỉ định cận lâm sàng | RecordServiceDirectory | RecordServiceRepository | ServiceOrderRequest, ServiceOrderRow |
| Nhận phiếu, trả kết quả, kiểm tra quyền truy cập ảnh | LabWorkspaceService, LabResultAccess | LabWorkspaceRepository | LabResultRequest, LabBoard |
| Quản lý đơn thuốc | PrescriptionDirectory | PrescriptionRepository | PrescriptionRequest, PrescriptionRow |

## Giữ tương thích

- Giữ đường dẫn MVC, tên trường biểu mẫu, giao diện Thymeleaf và mẫu in. Một số phần hiển thị động, dòng chi tiết và dữ liệu in vẫn dùng `Map` để giữ các khóa hiện có.
- Repository thực thi SQL. Service xử lý quyền theo hồ sơ, điều kiện chuyển trạng thái và giao dịch. Các câu truy vấn có khóa vẫn chạy trong giao dịch của luồng tương ứng.
- Đơn thuốc phát sinh sau khi đã trả phí xét nghiệm tiếp tục dùng phiếu thu riêng. Giữ nguyên hóa đơn đã thanh toán và kiểm tra trùng giao dịch.
- Khi bật `browser.fixtures`, trang chỉ xem của quản trị viên được lưu riêng với hậu tố `_readonly`. Mẫu thu ngân chưa có nút thanh toán mang hậu tố `_noPayment`.

## Kiểm thử

Chỉ chạy trên SQL Server thử. Kiểm tra `src/test/resources/hospital-test.properties` trỏ tới `HTTTBENHVIEN_SPRING_TEST`. Bốn bảng phục vụ kiểm thử thanh toán đã được bổ sung trên CSDL thử bằng `docs/sql/PreparePaymentTests.sql`, gồm `PrescriptionPayments`, `PrescriptionPaymentDetails`, `PaymentTransactions` và `PaymentTransactionLines`.

```powershell
$env:HOSPITAL_TEST_SQL_SERVER='localhost:1433'
$env:CHECK_VNPAY_HTTP_ACCEPTANCE='false'
$env:CHECK_VNPAY_SANDBOX='false'
.\mvnw.cmd "-Dbrowser.fixtures=true" package
.\mvnw.cmd "-Dtest=PaymentConcurrencyTests,PaymentLedgerTests,PrescriptionSqlTests" test
```

- Bộ đầy đủ có 228 ca, 223 đạt và 5 ca cần kết nối VNPay bên ngoài được bỏ qua. Có thêm kiểm tra đơn nhiều thuốc, dòng trống giữa các trường kê đơn và số tiền tại quầy thu ngân.
- Chạy riêng 21 ca trong bộ trên gồm 4 ca đồng thời và hoàn tác, 14 ca sổ giao dịch và 3 ca thu thuốc phát sinh. Không phát sinh giao dịch với cổng thanh toán thật.
- Trên Edge, kiểm tra 30 mẫu trang thuộc phạm vi giai đoạn 4 ở hai kích thước 1440 × 950 và 390 × 844. Chạy riêng các kịch bản `--triage`, `--intake`, `--payment` của `src/test/browser/ui.mjs`. Các kịch bản này dùng HTML tạo từ kiểm thử MVC và mô phỏng tương tác cục bộ.
