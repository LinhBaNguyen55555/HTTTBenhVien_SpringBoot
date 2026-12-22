# Chuẩn bị tách Repository và DTO

Mốc so sánh là `4b61fd50f4273fce6d752c10ff4e002c31f70904` trên `main`. Nhánh làm việc là `codex/repository-dto-phase-1`.

Giai đoạn 1 chỉ thêm mô tả package và kiểm thử. Mã xử lý yêu cầu, truy vấn SQL, cấu hình, 159 mẫu HTML và tài nguyên tĩnh được giữ nguyên. Chưa chuyển luồng nào sang Repository hoặc DTO. Nhóm có thể dùng `git diff 4b61fd5...HEAD --stat` để đối chiếu các thay đổi đã commit.

## Cách phân chia mã nguồn

| Package trong `com.benhvien.htttbenhvien` | Trách nhiệm khi chuyển từng chức năng |
| --- | --- |
| `dto.request` | Nhận các trường được phép nhập. Giữ tên trường, kiểu dữ liệu, cách xử lý trường thiếu và chuỗi rỗng. Lấy người thao tác từ phiên đăng nhập. |
| `controller` và `controller.admin` | Giữ URL, phương thức HTTP, tên view, thuộc tính Model, thông báo lỗi, chuyển hướng và kiểm tra quyền hiện có. |
| `service` | Xử lý quy tắc nghiệp vụ và giao dịch. Giữ các bước đọc, kiểm tra và ghi liên quan trong cùng giao dịch. |
| `repository` | Tách truy vấn theo từng nghiệp vụ bằng JdbcClient hoặc JPA. Giữ tham số, điều kiện phạm vi truy cập, thứ tự, phân trang và khóa SQL hiện có. |
| `dto.response` | Chỉ trả dữ liệu cần cho màn hình hoặc API. Kiểm tra tên thuộc tính Thymeleaf và JSON, ngày giờ và tiền tệ sau khi đổi kiểu. |

## Hiện trạng ở mốc ban đầu

Trong 117 file Java chính, 51 file có dòng import trực tiếp `JdbcClient`, `JdbcTemplate` hoặc `EntityManager`. Có 54 file chứa khai báo hoặc cách dùng `Map<String, ...>`. Hai nhóm có thể trùng nhau. Một số Map chỉ dùng nội bộ, cần xem xét từng chỗ trước khi thay thế.

| Package | File có import truy cập dữ liệu | File có Map với khóa String |
| --- | ---: | ---: |
| controller (không tính admin) | 7 | 6 |
| controller.admin | 16 | 20 |
| catalog | 1 | 2 |
| service | 26 | 26 |
| security | 1 | 0 |

## Điểm bắt đầu cho giai đoạn 2

1. **Tin trên trang chủ** — `HomeController.index` gọi `PublicDirectory.latestNews`. Tách truy vấn đọc trước. Giữ ba bài Published mới nhất, thứ tự phụ theo ArticleID tăng dần, đường dẫn theo slug và ngày dạng dd/MM/yyyy. Mẫu `Home/Index.html` đang đọc `Title`, `Slug`, `Category` và `dateShort`, cần kiểm tra cả chữ hoa và chữ thường.
2. **Liên hệ** — `ContactController.send` đang nhận trực tiếp tham số và ghi bảng Contacts. Với `POST /Contact/Index`, giữ các trường FullName, Email, Phone, Subject và MessageContent. Máy chủ đặt Status bằng New. Giữ view, lỗi và chuyển hướng hiện tại khi tách.
3. **Danh mục khoa** — `DepartmentController` có SQL riêng cho danh sách và dùng `CatalogStore` cho thao tác chung. Kiểm tra bộ lọc, trường version và tình huống hai người sửa cùng bản ghi trước khi áp dụng cho các danh mục khác.

Kiểm thử mới trong `PublicWebsiteContractTests` kiểm tra HTML, kết quả gửi biểu mẫu và dữ liệu qua MockMvc. Các kiểm thử này không phụ thuộc kiểu trả về là Map hay DTO. Ca `PublicWebsiteTests.departmentRejectsStaleDeleteAndAcceptsCurrentConfirmation` kiểm tra xóa với phiên bản cũ.

## Kiểm thử trên máy phát triển

Dùng Java 27 và Maven Wrapper. Các lệnh dưới đây áp dụng cho máy có thư viện Maven đã tải, SQL Server thử ở localhost cổng 1433, CSDL `HTTTBENHVIEN_SPRING_TEST` gồm 24 bảng. Không trỏ kiểm thử sang CSDL đang vận hành.

```powershell
$env:HOSPITAL_TEST_SQL_SERVER = 'localhost:1433'
$env:CHECK_VNPAY_HTTP_ACCEPTANCE = 'false'
$env:CHECK_VNPAY_SANDBOX = 'false'
.\mvnw.cmd -o "-Dtest=PublicWebsiteContractTests,PublicWebsiteTests" test
.\mvnw.cmd -o "-Dtest=!PaymentConcurrencyTests,!PaymentLedgerTests,!PrescriptionSqlTests" package
```

Giới hạn chỉ áp dụng cho lệnh trên. Cấu hình Maven vẫn giữ nguyên. Ba lớp bị loại khỏi lần chạy này gồm 21 ca cần các bảng PrescriptionPayments, PrescriptionPaymentDetails, PaymentTransactions và PaymentTransactionLines. Khi CSDL thử đã có đủ bốn bảng, chạy lại `.\mvnw.cmd -o test` để kiểm tra cả ba lớp. Năm ca kết nối sandbox cần cấu hình riêng.

Trước khi thêm package, bộ kiểm thử đã chọn có 191 ca đạt và 5 ca bỏ qua. Xem kết quả từng lớp trong `target/surefire-reports`. Khi kiểm tra nhiều lần, đối chiếu thời điểm báo cáo vì Maven có thể giữ file của lớp không được chọn ở lần chạy mới nhất.

## Kết quả sau khi chuẩn bị

- Ba ca mới đều đạt. Lần chạy lại bộ đã chọn có 194 ca đạt, 5 ca bỏ qua, Maven đóng gói thành công.
- Ở lần đóng gói đầu, `DoctorWorkspaceTests.generatesLocalQrAndAcceptsOnlyMatchingSignedAmounts` gặp `com.google.zxing.NotFoundException` khi đọc ảnh QR. Cùng ca đó đạt ở mốc ban đầu và lần chạy lại, không có thay đổi mã giữa hai lần đóng gói. Chưa xác định nguyên nhân. Kiểm tra lại trước khi chuyển phần thanh toán.
- Không thay đổi cấu trúc CSDL. Đối chiếu số bản ghi ở Patients, PatientAccounts, Appointments, MedicalRecords và Invoices trên CSDL thử cho kết quả như trước khi chạy.
