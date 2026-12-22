# Giai đoạn 3 · Tài khoản, hồ sơ bệnh nhân và đặt khám

Nhánh `codex/repository-dto-phase-3` kế thừa giai đoạn 2 tại `94f8887`. Dùng `git diff 94f8887...HEAD --stat` để đối chiếu riêng giai đoạn này. Không cần chạy SQL hay nhập lại BACPAC.

## Tra cứu theo luồng

| Luồng | Lớp xử lý | Repository | DTO chính |
| --- | --- | --- | --- |
| Đăng ký mới, cấp mã và kích hoạt hồ sơ đã có | PatientRegistrationService | PatientRegistrationRepository | RegistrationRequest |
| Đăng nhập nhân viên và bệnh nhân | HospitalAuthenticationProvider | LoginRepository | LoginRow chỉ dùng nội bộ để xác thực |
| Hồ sơ, lịch sử khám, kết quả, đơn thuốc, thông báo và ảnh đại diện | PatientProfileService, PatientProfileEditor | PatientProfileRepository | ProfileUpdateRequest, PatientProfile, ProfileOverview, PatientRecordPage, AppointmentNotifications |
| Đặt khám cho chính mình và người thân | PatientBookingService | PatientBookingRepository | BookingRequest, BookingDetails, BookingPage |
| Nhân viên quản lý hồ sơ bệnh nhân | PatientDirectoryService | PatientDirectoryRepository | PatientDirectoryRequest, PatientDirectoryRow |
| Nhân viên quản lý lịch hẹn | AppointmentService | AppointmentRepository | AppointmentRequest, AppointmentDetails, AppointmentRow, AppointmentOptions |

Các truy vấn dùng JdbcClient và EntityManager như trước. Câu điều kiện dùng chung cho ca trực được đặt ở `repository/ScheduleSql.java`. Phần quản trị tài khoản nhân viên và nghiệp vụ lập lịch trực ngoài phạm vi đợt này.

## Những điểm cần giữ khi sửa tiếp

- Tài khoản đăng nhập và vai trò được lấy từ quy trình xác thực hiện có. Không đưa mật khẩu hoặc mã kích hoạt từ yêu cầu đăng ký vào dữ liệu trả về cho trang.
- Lễ tân phải xác minh trước khi cấp mã. Khi kích hoạt, giữ nguyên mã bệnh nhân và lịch sử liên quan, đồng thời dừng quyền của người từng đặt hộ trong cùng giao dịch.
- Chủ hồ sơ được xác định từ phiên đăng nhập. Khi đặt cho người thân đã có hồ sơ, cả truy vấn khóa và lệnh cập nhật đều kiểm tra quan hệ với chủ tài khoản.
- Đặt khám cho mình giữ giá trị cũ khi ô bổ sung để trống. Khi chỉnh sửa hồ sơ, một số ô như email có thể xóa bằng chuỗi rỗng. Bỏ qua trường chưa gửi và giữ CCCD, BHYT khi để trống.
- Giữ kiểm tra lịch trực, giới hạn 15 lượt trong một khung giờ đặt trực tuyến và cách loại các lịch đã hủy. Giữ cách tính số thứ tự khi nhân viên tạo lịch.
- Giữ cả hai cách viết `AppId` và `AppID` trong DTO phục vụ các biểu mẫu và liên kết hiện có. Một số Map còn dùng khi điền lại biểu mẫu lỗi và gắn tham số SQL.

## Kiểm thử trên CSDL riêng

Dùng Java 27, Maven Wrapper và CSDL `HTTTBENHVIEN_SPRING_TEST` ở máy cục bộ. Hai lệnh dưới đây dùng các thư viện đã có trong bộ nhớ đệm Maven.

```powershell
$env:HOSPITAL_TEST_SQL_SERVER = 'localhost:1433'
$env:CHECK_VNPAY_HTTP_ACCEPTANCE = 'false'
$env:CHECK_VNPAY_SANDBOX = 'false'
.\mvnw.cmd -o "-Dbrowser.fixtures=true" "-Dtest=PatientActivationTests,PatientActivationCodesTests,WorkspaceLoginTests,PublicWebsiteTests,DoctorScheduleTests,PatientDirectoryTests,OutpatientJourneyTests,LabWorkspaceTests,StaffDirectoryScreensTests,ClinicalOrderDirectoryTests" test
.\mvnw.cmd -o "-Dbrowser.fixtures=true" "-Dtest=!PaymentConcurrencyTests,!PaymentLedgerTests,!PrescriptionSqlTests" package
```

- 65 ca trọng tâm đều đạt. Ba ca mới trong `PatientActivationTests` kiểm tra quyền xem thông báo và ảnh sau kích hoạt, giới hạn đặt lịch khi đủ chỗ và sau khi hủy, cách xử lý trường bỏ trống và trường không gửi.
- Edge kiểm tra 19 trang mẫu do MockMvc kết xuất ở 1440 × 950 và 390 × 844. Kịch bản `src/test/browser/ui.mjs --booking` kiểm tra đăng nhập, chuyển người khám, phục hồi thông tin, lọc bác sĩ và kiểm tra thời gian. Các thao tác ghi được kiểm tra bằng MockMvc trên CSDL thử.
- Lần đóng gói có 200 ca đạt, 5 ca VNPay bỏ qua. CSDL thử có 24 bảng, thiếu PrescriptionPayments, PrescriptionPaymentDetails, PaymentTransactions và PaymentTransactionLines. Vì vậy lệnh trên loại riêng 21 ca của ba lớp kiểm thử thanh toán. Không thay đổi cấu hình Maven để loại kiểm thử.
- Trước và sau khi chạy, số dòng ở Patients, PatientAccounts, Appointments, MedicalRecords và Invoices trong CSDL thử lần lượt là 1, 1, 0, 0 và 0.
