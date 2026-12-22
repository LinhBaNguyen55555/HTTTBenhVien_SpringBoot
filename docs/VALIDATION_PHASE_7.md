# Giai đoạn 7 · Kiểm tra dữ liệu và lịch hẹn

Nhánh `codex/phase-7-validation` xuất phát từ `main` tại `82ce5bd`. Giai đoạn này chỉ đổi cách kiểm tra và ghi dữ liệu trong Spring Boot. Giữ nguyên giao diện, phân quyền, cấu hình, mẫu in, bảng và dữ liệu cũ. Không cần nhập lại BACPAC.

## Các trường hợp cần kiểm tra khi bảo trì

| Tình huống | Kết quả mong đợi |
| --- | --- |
| Cùng bệnh nhân, bác sĩ, ngày và giờ trên web hoặc tại quầy | Chỉ có một lịch chưa hủy. Lần gửi bị từ chối không thay đổi hồ sơ. |
| Hai người thân dùng cùng số liên hệ | Đối chiếu theo mã bệnh nhân. Hai người khác nhau có thể đặt cùng giờ nếu còn chỗ. |
| Đổi giờ hoặc xác nhận lịch | Không tính lịch đang sửa là lịch trùng. Không cho chuyển sang ca đóng hoặc ca khác đã đầy. |
| Hủy lịch, sau đó đặt lại | Trả chỗ cho ca còn mở. Vẫn được hủy lịch hiện có khi ca đã đóng. |
| Ngày đã có lịch trực của bác sĩ | Chỉ nhận đúng buổi đang mở. Nếu trang không gửi mã ca, máy chủ tìm ca theo bác sĩ, ngày và giờ. |
| Ngày chưa có lịch trực nào của bác sĩ | Giữ quy tắc đặt theo khung giờ của website. Nếu có gửi mã ca thì mã phải hợp lệ. |
| Ca trực có giới hạn | Kiểm tra giới hạn của ca và mức 15 người của một khung giờ. Tính cả lịch cũ chưa gắn mã ca theo bác sĩ, ngày và buổi. |
| Sửa ca đã có lịch hẹn | Cho phép đóng ca. Chặn đổi bác sĩ, ngày, buổi hoặc giảm giới hạn xuống dưới số lượt đang giữ chỗ. |
| Ngày sinh trong tương lai | Từ chối khi đặt khám, sửa hồ sơ, quản lý bệnh nhân, tiếp đón và cập nhật thông tin cấp cứu. |
| Email không hợp lệ | Kiểm tra trên máy chủ. Vẫn cho phép bỏ trống ở các mục tùy chọn. |
| Đặt cho người thân đã lưu, thiếu trường giới tính | Giữ giới tính trong hồ sơ, không mặc định lại. |

## Mã xử lý

- `AppointmentAvailability` kiểm tra chỗ và lịch trùng trong giao dịch lưu lịch của `PatientBookingService` và `AppointmentService`. `AppointmentRepository` giữ khóa SQL Server. `ScheduleSql` quy định cách đếm lịch còn hiệu lực.
- `DoctorScheduleService` bảo vệ lịch đã có người đặt. Các hồ sơ, lịch trùng hoặc lịch thiếu mã ca có từ trước không bị tự động sửa hoặc xóa.
- `InputRules` dùng chung cho ngày sinh và email. Kiểm tra email chỉ xác nhận cú pháp, không xác minh chủ hộp thư.
- Các kiểm tra mới hoạt động ở tầng ứng dụng. Ghi SQL trực tiếp ngoài Spring Boot không đi qua các quy tắc này.

## Nghiệm thu

- Môi trường SQL Server `HTTTBENHVIEN_SPRING_TEST` có 28 bảng và 21 bản ghi trước và sau kiểm thử. Hai ca đồng thời dùng giao dịch riêng và dọn bản ghi theo mã được tạo trong ca thử.
- Maven đóng gói thành công. 250 trong 255 ca đạt, 0 thất bại. Bỏ qua 4 ca của `SandboxHttpAcceptanceTests` và 1 ca của `VnPaySandboxTest` cần kết nối VNPay bên ngoài.
- Bổ sung 16 ca, gồm 12 ca lịch hẹn và biểu mẫu, 2 ca đồng thời, 1 ca sửa hồ sơ nhân viên và 1 ca nhận diện bệnh nhân cấp cứu.
- Kiểm tra lại luồng ngoại trú, cấp cứu, phân quyền, cận lâm sàng, thu ngân, BHYT, khoản thuốc phát sinh, tồn kho, cấp phát, báo cáo và các mẫu in bằng bộ kiểm thử hiện có.
- Edge kiểm tra 155 mẫu trang sinh từ kiểm thử MVC ở 1440 × 950 và 390 × 844. Hai mẫu mở lại sau lỗi nhập được kiểm tra riêng bằng kịch bản tiếp nhận. Đã kiểm tra nhập liệu khi chuyển giữa bản thân và người thân, khôi phục dữ liệu, đăng nhập, tiếp nhận, phân loại cấp cứu và thanh toán mô phỏng. Không phát sinh giao dịch VNPay thật.
