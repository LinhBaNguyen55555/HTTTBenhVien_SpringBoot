# Giai đoạn 5 · Tài chính, thanh toán và dược

Nhánh `codex/repository-dto-phase-5` kế thừa giai đoạn 4 tại `8e65108`. Dùng `git diff 8e65108...HEAD --stat` để kiểm tra riêng giai đoạn này. Không cần nhập lại BACPAC hay chạy thêm SQL khi chuyển nhánh.

## Tra cứu theo luồng

| Luồng | Lớp xử lý | Repository | DTO chính |
| --- | --- | --- | --- |
| Quản lý hóa đơn, chi tiết, BHYT và giảm giá | InvoiceService | InvoiceRepository | InvoiceRequest, InvoiceRow |
| Tổng hợp các khoản thu, thu viện phí và in phiếu | CashierBilling | CashierRepository | CashierBoard, PaymentRequest, InvoicePrint |
| Tra cứu đơn, cảnh báo kho, cấp phát và in đơn | PharmacyService | PharmacyRepository | DispenseRequest, PharmacyBoard, PharmacyStock, PrescriptionPrint |
| Phiếu thu riêng cho đơn thuốc phát sinh | PrescriptionPayments | PrescriptionPaymentRepository | PrescriptionReceipt |
| QR tại phòng khám, thông báo thanh toán và kiểm tra CSDL của môi trường VNPay thử | VnPayService, SandboxPaymentAudit | VnPayRepository | VnPayNotification |
| Tạo yêu cầu, ghi nhận kết quả, đối soát và tra cứu giao dịch | PaymentLedger | PaymentLedgerRepository | PaymentOrder, PaymentTransaction, PaymentHistoryQuery, PaymentHistoryRow |
| Doanh thu và nợ viện phí, nợ tiền thuốc | RevenueSource | RevenueRepository | FinancialReport |
| Báo cáo theo kỳ, biểu đồ và các khoản thu cao nhất | FinancialReportService | FinancialReportRepository | FinancialReportQuery, FinancialReport |

## Các điểm cần giữ khi bảo trì

- Controller giữ nguyên đường dẫn, tên tham số và các thuộc tính của trang. Các trường trong DTO dùng cho Thymeleaf giữ cách viết hoa tương ứng với mẫu hiện có. Một số dòng đơn thuốc, dữ liệu in và danh sách giao dịch giá trị cao vẫn dùng `Map` để tương thích với các trường động.
- Service kiểm tra hồ sơ, phân quyền, số tiền, trạng thái và điều kiện cấp phát. Repository thực hiện truy vấn. Khóa hóa đơn, đơn thuốc, kho và giao dịch vẫn nằm trong phạm vi giao dịch của nghiệp vụ.
- Khi bệnh nhân đã trả tiền xét nghiệm, khoản thu thuốc phát sinh có số tiền và ngày thu riêng. Giữ giá tại thời điểm thanh toán để in lại phiếu. Một hóa đơn có nhiều dòng chỉ được cộng một lần.
- VnPayService xác minh chữ ký và mã đơn vị trước khi tạo VnPayNotification. Kết quả cần đối soát tiếp tục chặn thu lại. Phân biệt trạng thái đã trả tiền với trạng thái đã cấp thuốc.

## Kiểm thử

CSDL SQL Server thử `HTTTBENHVIEN_SPRING_TEST` có 28 bảng, bao gồm bốn bảng thanh toán bổ sung ở giai đoạn 4. Chỉ chạy các kiểm thử SQL trên CSDL thử. Với Java 27 và Maven Wrapper trên Windows, dùng PowerShell tại thư mục có `pom.xml`.

```powershell
$env:HOSPITAL_TEST_SQL_SERVER='localhost:1433'
$env:CHECK_VNPAY_HTTP_ACCEPTANCE='false'
$env:CHECK_VNPAY_SANDBOX='false'
.\mvnw.cmd "-Dbrowser.fixtures=true" package
.\mvnw.cmd "-Dtest=CashierWorkspaceTests,PharmacyWorkspaceTests,PrescriptionPaymentFlowTests,PaymentRulesTests,VnPayCallbackTests,PaymentConcurrencyTests,PaymentLedgerTests,PrescriptionSqlTests" test
.\mvnw.cmd "-Dtest=PaymentConcurrencyTests,PaymentLedgerTests,PrescriptionSqlTests" test
```

Các nhóm dưới đây có ca trùng nhau. Không cộng số ca giữa các lần chạy.

- Trước khi tách lớp, 86 ca liên quan trực tiếp đều đạt. Bốn ca bổ sung kiểm tra quyền bác sĩ khi in, báo cáo thu một lần, tổng hợp hóa đơn theo nhóm và ngưỡng cảnh báo kho.
- Maven đóng gói thành công. Trong 232 ca, 227 đạt và 5 ca cần môi trường VNPay bên ngoài được bỏ qua. Toàn bộ 90 ca thuộc tám lớp kiểm thử tài chính, thanh toán và dược đều đạt.
- Chạy lại riêng 21 ca thanh toán trên SQL Server thử. Cả 4 ca đồng thời và hoàn tác, 14 ca sổ giao dịch và 3 ca thu thuốc phát sinh đều đạt.
- Edge kiểm tra 19 mẫu trang ở kích thước 1440 × 950 và 390 × 844. Kịch bản `src/test/browser/ui.mjs --payment` kiểm tra thao tác trên năm mẫu trang, gồm tính tiền sau BHYT, chống bấm gửi hai lần, mở lại hộp thoại và thử lại mã QR. Các mẫu này được tạo từ kiểm thử MVC. Không gửi giao dịch thật tới VNPay.
- Mẫu trang quản trị có thể chứa danh sách bệnh án trống. Để kiểm tra điền biểu mẫu bằng dữ liệu cùng hồ sơ, chạy riêng `.\mvnw.cmd "-Dbrowser.fixtures=true" "-Dtest=CashierWorkspaceTests#managesInvoiceAndPreservesClinicalLineReferences" test`. Mẫu thu ngân này đã qua kiểm tra các trường bắt buộc ở cả hai kích thước.