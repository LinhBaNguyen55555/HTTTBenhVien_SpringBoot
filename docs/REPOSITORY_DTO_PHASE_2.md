# Giai đoạn 2 · Website công khai và quản trị danh mục

Nhánh `codex/repository-dto-phase-2` kế thừa giai đoạn 1 tại `350325c`. Dùng `git diff 350325c...HEAD --stat` để xem riêng thay đổi giai đoạn này.

## Tra cứu theo chức năng

| Chức năng | Repository | Ví dụ DTO |
| --- | --- | --- |
| Trang chủ, giới thiệu, chuyên khoa, bác sĩ, bảng giá | PublicDirectoryRepository | HospitalOverview, NewsPreview, Specialty, DoctorCard, ServicePrice |
| Danh sách và chi tiết tin | NewsRepository | NewsFilter, NewsPage, NewsDetails |
| Quản trị bài viết và menu, điều hướng website | ArticleRepository, WebMenuRepository | ArticleRequest, ArticleDetails, WebMenuRequest, Menu |
| Gửi và xử lý liên hệ | ContactRepository | ContactRequest, ContactResolution, ContactSummary |
| Tra cứu dữ liệu cho chatbot | ChatDirectoryRepository | Giữ định dạng các dòng văn bản trả về cho GeminiChatService |
| Danh mục chung và ghi dữ liệu | CatalogRepository | CatalogQuery, CatalogSaveRequest, CatalogPage, CatalogOption, CatalogRelated |
| Khoa, phòng, giường, nhân viên | FacilityRepository | DepartmentRow, RoomRow, BedRow, BedStatus, EmployeeRow |
| Dịch vụ y tế và ICD | ClinicalCatalogRepository | MedicalServiceRow, IcdRow |
| Kho thuốc, vật tư và cảnh báo tồn kho | StockRepository | StockRow.Medicine, StockRow.Supply, InventoryAlerts |

Các lớp truy cập SQL dùng `JdbcClient`. DTO nằm trong `dto.request` và `dto.response`. Một số thuộc tính giữ cách viết như `DeptID`, `Title` và `IsOccupied` để Thymeleaf đọc đúng tên hiện tại.

Cả `/danh-muc` và các màn hình `/Admin` tiếp tục dùng `CatalogStore` để kiểm tra dữ liệu, phiên bản, ảnh và điều kiện xóa. Lệnh khóa bản ghi và cập nhật chạy trong cùng giao dịch. Các cột thay đổi theo định nghĩa danh mục nên phần biểu mẫu dùng chung và dữ liệu để tính phiên bản vẫn dùng `Map`. Chỉ các trường trong định nghĩa danh mục được ghi. Ảnh tải lên được xử lý riêng.

Chưa chuyển các luồng tài khoản, đặt khám, hồ sơ bệnh nhân, khám chữa bệnh và thanh toán. Không cần nhập lại BACPAC hay chạy SQL cho giai đoạn này.

## Kiểm thử

Chỉ chạy trên CSDL thử riêng `HTTTBENHVIEN_SPRING_TEST` với Java 27 và các thư viện đã có trong bộ nhớ đệm Maven.

```powershell
$env:HOSPITAL_TEST_SQL_SERVER = 'localhost:1433'
$env:CHECK_VNPAY_HTTP_ACCEPTANCE = 'false'
$env:CHECK_VNPAY_SANDBOX = 'false'
.\mvnw.cmd -o "-Dtest=PublicWebsiteContractTests,PublicWebsiteTests,CatalogTests,FacilityManagementTests,ClinicalCatalogScreenTests,StaffDirectoryScreensTests" test
.\mvnw.cmd -o "-Dbrowser.fixtures=true" "-Dtest=!PaymentConcurrencyTests,!PaymentLedgerTests,!PrescriptionSqlTests" package
```

- 47 ca thuộc 6 lớp trọng tâm đều đạt, gồm 3 ca mới kiểm tra xung đột phiên bản giữa hai màn hình sửa khoa, lọc trường cập nhật nhân viên và lượt xem bài viết đã xuất bản.
- Tổng cộng 197 ca đạt, 5 ca VNPay bỏ qua. Lệnh đóng gói loại riêng 21 ca ở 3 lớp do CSDL thử còn thiếu PrescriptionPayments, PrescriptionPaymentDetails, PaymentTransactions và PaymentTransactionLines. Các lớp này vẫn giữ nguyên trong dự án.
- Kiểm tra 74 trang HTML do MockMvc kết xuất bằng Edge với kích thước 1440 × 950 và 390 × 844. Kiểm tra lỗi JavaScript và tài nguyên CSS/JS trên trang mẫu. Các thao tác ghi dữ liệu được kiểm tra riêng bằng MockMvc.
- So sánh với giai đoạn 1 bằng `git diff 350325c -- src/main/resources pom.xml`. Không có thay đổi ở các mẫu HTML, tài nguyên tĩnh, cấu hình ứng dụng hoặc Maven.
