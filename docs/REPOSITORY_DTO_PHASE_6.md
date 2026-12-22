# Giai đoạn 6 · Tài khoản nhân viên, lịch trực và tổng quan quản trị

Nhánh `codex/repository-dto-phase-6` kế thừa giai đoạn 5 tại `2bb1699`. Dùng `git diff 2bb1699...HEAD --stat` để xem riêng thay đổi của giai đoạn này. Không cần nhập lại BACPAC hay chạy thêm SQL.

## Tra cứu theo nghiệp vụ

| Luồng | Service | Repository | DTO chính |
| --- | --- | --- | --- |
| Tài khoản nhân viên, phân vai trò, khóa và mở khóa | StaffAccountService | StaffAccountRepository | StaffAccountRequest, StaffAccountRow, StaffOption |
| Hồ sơ cá nhân, ảnh đại diện và đổi mật khẩu | StaffAccountService | StaffAccountRepository | StaffProfileRequest, StaffProfile |
| Lịch trực, lịch cá nhân, số lượt đặt và giới hạn mỗi ca | DoctorScheduleService | DoctorScheduleRepository | DoctorScheduleRequest, DoctorScheduleRow, StaffOption |
| Tổng quan quản trị, biểu đồ 7 hoặc 30 ngày, doanh thu | AdminDashboardService | AdminDashboardRepository, RevenueRepository | AdminDashboard |
| Khoa, phòng, giường và nhân viên | FacilityService | FacilityRepository | FacilityDirectory, BedStatus, RoomBed |
| Dịch vụ y tế và từ điển ICD | ClinicalCatalogService | ClinicalCatalogRepository | ClinicalDirectory, IcdRow |
| Thuốc, vật tư, hạn dùng và cảnh báo tồn kho | StockCatalogService | StockRepository | StockPage, InventoryAlerts |
| Tên CSDL cho `/test-db` và kiểm tra môi trường thanh toán thử | DatabaseStatusService, SandboxPaymentAudit | DatabaseStatusRepository | DatabaseStatus |

## Khi bảo trì

- Controller giữ các đường dẫn, tên tham số và tên thuộc tính cấp cho Thymeleaf. Các thao tác ghi danh mục chung vẫn qua `CatalogStore` và `CatalogRepository`. Biểu mẫu danh mục động và dữ liệu nhập lại sau lỗi lịch trực vẫn dùng `Map` để giữ được cả giá trị chưa hợp lệ.
- Service giữ quy tắc nghiệp vụ và phạm vi giao dịch. Repository giữ truy vấn và khóa khi kiểm tra trùng tài khoản, đổi mật khẩu hoặc lưu ca trực. Mật khẩu không được đưa vào dữ liệu trả về biểu mẫu.
- Dashboard dùng chung nguồn doanh thu với báo cáo tài chính. Cờ thu riêng tiền thuốc vẫn quyết định có tính thêm các phiếu thu phát sinh hay không. Cảnh báo kho vẫn chỉ tải khi quản trị viên mở giao diện có sử dụng cảnh báo.
- Các controller không còn nhập trực tiếp lớp Repository. Không đổi mẫu trang, tài nguyên tĩnh, cấu hình, phân quyền, entity hay cấu trúc cơ sở dữ liệu.

## Kiểm thử trên HTTTBENHVIEN_SPRING_TEST

- Cả 88 ca kiểm tra tập trung đều đạt trước và sau khi tách lớp.
- `AdministrativeWorkflowTests` có 7 ca mới kiểm tra tài khoản trùng, xác nhận mật khẩu sai, trùng ca trực, quyền lễ tân, kỳ thống kê và lịch chờ trong ngày, doanh thu đã thu trong tháng và phản hồi của `/test-db`. Mỗi ca xác nhận tên CSDL trước khi tạo dữ liệu và hoàn tác khi kết thúc.
- Maven đóng gói thành công. Trong 239 ca có 234 ca đạt, không có ca thất bại. Bỏ qua 4 ca của `SandboxHttpAcceptanceTests` và 1 ca của `VnPaySandboxTest` cần kết nối bên ngoài.
- Edge kiểm tra 51 mẫu trang từ kiểm thử MVC ở 1440 × 950 và 390 × 844. Không phát hiện lỗi JavaScript, thiếu CSS hoặc JavaScript hay tràn ngang toàn trang. Kịch bản `ui.mjs --payment` cũng đạt trên 5 mẫu trang dùng phản hồi mô phỏng. Không gửi giao dịch thật.
- Có 9 biểu mẫu thiếu dữ liệu bắt buộc và một mẫu thử từ chối giá dịch vụ âm. Để kiểm tra khi có nhân viên chưa liên kết tài khoản, chạy lại `.\mvnw.cmd "-Dbrowser.fixtures=true" "-Dtest=AdministrativeWorkflowTests#duplicateUsernameAndLinkedEmployeeDoNotCreateAccountsOrEchoPassword" test`. Khi chọn nhân viên có sẵn, điền các ô bắt buộc và sửa giá, cả 105 biểu mẫu đều qua kiểm tra hợp lệ của trình duyệt ở mỗi kích thước. Bước này không gửi biểu mẫu. Kiểm thử MVC kiểm tra riêng các thao tác ghi.
- CSDL thử có 28 bảng và 21 bản ghi sau khi chạy, bằng số lượng trước kiểm thử.
