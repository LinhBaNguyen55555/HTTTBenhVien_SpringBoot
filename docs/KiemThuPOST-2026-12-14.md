# Kiểm thử gửi dữ liệu ngày 14/12/2026

Lượt kiểm thử cuối có 124 bài đạt, không có lỗi. Bài gọi VNPay Sandbox được bỏ qua theo yêu cầu. 100 tên thao tác POST trong các controller ASP.NET đã được đối chiếu với đường dẫn thực sự được gọi bằng MockMvc. Các đường dẫn có tham số ID được gộp theo tên thao tác. Tên DeleteConfirmed trong Razor tương ứng với action Delete.

Một mã 200 hoặc 302 chỉ cho thấy phản hồi HTTP. Các bài kiểm thử xác nhận nghiệp vụ riêng bằng trạng thái trả về, kiểm tra quyền, nội dung và truy vấn lại dữ liệu. Bảng này không chứng minh mọi tổ hợp dữ liệu hoặc mọi nhánh nghiệp vụ đều đã chạy.

## Các trường hợp bổ sung

- Bác sĩ chỉ hủy được lịch hợp lệ của mình. Lý do hủy được nối một lần vào ghi chú cũ. Lịch đã tiếp nhận không bị gắn nhãn trễ, các trạng thái hủy cũ không bị xử lý lại.
- Khoa thiếu vị trí được báo lỗi. Sau khi sửa thành công, thao tác xóa dùng phiên bản cũ bị chặn với mã 409. Bản xác nhận mới xóa được khoa chưa có ràng buộc.
- Sửa phòng có giường và kiểm tra lại số phòng đã lưu. Xóa chỉ định đang chờ chưa ghi hóa đơn từ biểu mẫu xác nhận và kiểm tra lại SQL Server.

## Bằng chứng theo đường dẫn

Kết quả response nghĩa là không có khóa thông báo success hoặc error. Cột kết quả ghi các cặp mã HTTP và loại thông báo, không chứa dữ liệu người dùng.

| Thao tác POST | Kết quả đã quan sát |
|---|---|
| /Account/Login | 302-response |
| /Account/Logout | 302-response |
| /Account/Register | 200-response, 302-response |
| /Admin/Account/Create | 200-invalid, 302-success |
| /Admin/Account/Delete | 302-success, 403-response |
| /Admin/Account/Edit | 302-success |
| /Admin/Account/Login | 302-response |
| /Admin/Account/Logout | 302-response, 403-response |
| /Admin/Account/Profile | 200-invalid, 302-success |
| /Admin/Account/ToggleStatus | 302-success, 403-response |
| /Admin/Appointment/Create | 302-success |
| /Admin/Appointment/Delete | 302-success |
| /Admin/Appointment/Edit | 200-invalid, 302-success |
| /Admin/Article/Create | 302-success |
| /Admin/Article/Delete | 302-success |
| /Admin/Article/Edit | 302-success |
| /Admin/Bed/Create | 302-success |
| /Admin/Bed/Delete | 302-success |
| /Admin/Bed/Edit | 302-success |
| /Admin/CashierWorkspace/ProcessPayment | 302-error, 302-response, 302-success, 403-response |
| /Admin/Contact/Delete | 302-success |
| /Admin/Contact/Resolve | 302-success |
| /Admin/Department/Create | 302-success |
| /Admin/Department/Delete | 302-success, 409-response |
| /Admin/Department/Edit | 200-invalid, 302-success |
| /Admin/DoctorSchedule/Create | 200-invalid, 302-success |
| /Admin/DoctorSchedule/Delete | 302-error, 302-success |
| /Admin/DoctorSchedule/Edit | 302-success |
| /Admin/DoctorWorkspace/AddPrescription | 302-error, 302-success |
| /Admin/DoctorWorkspace/AddRecordService | 302-success |
| /Admin/DoctorWorkspace/CancelAppointment | 302-error, 302-success |
| /Admin/DoctorWorkspace/ConfirmBankTransferPayment | 200-response |
| /Admin/DoctorWorkspace/ConfirmRecordServices | 302-success |
| /Admin/DoctorWorkspace/DeletePrescription | 302-success |
| /Admin/DoctorWorkspace/DeleteRecordService | 302-error, 302-success |
| /Admin/DoctorWorkspace/EditPrescription | 302-success |
| /Admin/DoctorWorkspace/EditRecordService | 302-error, 302-success |
| /Admin/DoctorWorkspace/SaveRecord | 302-error, 302-success |
| /Admin/DoctorWorkspace/UnlockRecordServices | 302-error, 302-success |
| /Admin/DoctorWorkspace/UpdatePatientHistory | 302-success |
| /Admin/EmergencyWorkspace/AddEmergencyService | 302-error, 302-success |
| /Admin/EmergencyWorkspace/AddPrescription | 302-success |
| /Admin/EmergencyWorkspace/DeletePrescription | 302-success |
| /Admin/EmergencyWorkspace/Discharge | 302-error, 302-success |
| /Admin/EmergencyWorkspace/EditPrescription | 302-success |
| /Admin/EmergencyWorkspace/SaveRecord | 302-error, 302-success |
| /Admin/EmergencyWorkspace/Transfer | 302-success |
| /Admin/EmergencyWorkspace/Triage | 302-error, 302-success |
| /Admin/EmergencyWorkspace/UpdatePatientInfo | 302-success |
| /Admin/EmergencyWorkspace/UpdateTriage | 302-error, 302-success |
| /Admin/Employee/Create | 302-success |
| /Admin/Employee/Delete | 302-error, 302-success |
| /Admin/Employee/Edit | 302-success |
| /Admin/IcdDictionary/Create | 200-invalid, 302-success |
| /Admin/IcdDictionary/Delete | 302-error, 302-success |
| /Admin/IcdDictionary/Edit | 302-success |
| /Admin/IcdDictionary/ToggleStatus | 302-success |
| /Admin/Invoice/Create | 302-error, 302-success, 403-response |
| /Admin/Invoice/Delete | 302-error, 302-success, 403-response |
| /Admin/Invoice/Edit | 302-error, 302-success, 403-response |
| /Admin/LabWorkspace/AcceptRequest | 302-error, 302-success |
| /Admin/LabWorkspace/SubmitResult | 302-success |
| /Admin/MedicalRecord/Create | 302-success |
| /Admin/MedicalRecord/Delete | 302-error, 302-success |
| /Admin/MedicalRecord/Edit | 302-success |
| /Admin/MedicalService/Create | 200-invalid, 302-success |
| /Admin/MedicalService/Delete | 302-error, 302-success |
| /Admin/MedicalService/Edit | 302-success |
| /Admin/MedicalSupply/Create | 302-success |
| /Admin/MedicalSupply/Delete | 302-success |
| /Admin/MedicalSupply/Edit | 302-success |
| /Admin/Medicine/Create | 302-success |
| /Admin/Medicine/Delete | 302-error, 302-success |
| /Admin/Medicine/Edit | 302-success |
| /Admin/Patient/Create | 200-invalid, 302-success |
| /Admin/Patient/Delete | 302-error, 302-success |
| /Admin/Patient/Edit | 302-success |
| /Admin/PharmacyWorkspace/DispensePrescription | 302-error, 302-success |
| /Admin/PharmacyWorkspace/PayAndDispensePrescription | 302-error, 302-success |
| /Admin/Prescription/Create | 302-success |
| /Admin/Prescription/Delete | 302-error, 302-success |
| /Admin/Prescription/Edit | 200-invalid, 302-success |
| /Admin/ReceptionWorkspace/AutoConfirmAll | 302-response, 302-success, 403-response |
| /Admin/ReceptionWorkspace/CancelAppointment | 302-success |
| /Admin/ReceptionWorkspace/CheckIn | 302-error, 302-success |
| /Admin/ReceptionWorkspace/UpdateStatus | 302-success |
| /Admin/ReceptionWorkspace/WalkIn | 302-success |
| /Admin/RecordService/Create | 302-success |
| /Admin/RecordService/Delete | 302-error, 302-success |
| /Admin/RecordService/Edit | 200-invalid, 302-success, 404-response |
| /Admin/Room/Create | 302-success |
| /Admin/Room/Delete | 302-success |
| /Admin/Room/Edit | 302-success |
| /Admin/WebMenu/Create | 302-success |
| /Admin/WebMenu/Delete | 302-error, 302-success |
| /Admin/WebMenu/Edit | 200-invalid, 302-success |
| /AiChat/SendMessage | 200-response |
| /Booking/Index | 200-response, 302-response |
| /Contact/Index | 302-response |
| /Profile/Edit | 302-success |

Chạy lại từ dự án Spring đã cấu hình CSDL thử với `./mvnw.cmd "-Daudit.actions=true" test`. Tệp target/post-coverage-<pid>.tsv chứa nhật ký của từng tiến trình thử.

## Dữ liệu động trên giao diện

- GetTimeSlots trả về đúng 8 giờ buổi sáng, 8 giờ buổi chiều, 6 giờ buổi tối và danh sách rỗng với ca không tồn tại.
- GetNotifications trả lịch đã xác nhận thuộc bệnh nhân hoặc người thân, loại lịch bị hủy. GetVitalSignsHistory đọc được các lần đo nối tiếp và lịch sử theo định dạng cũ.
- SearchByPhone phân biệt không có kết quả với nhiều hồ sơ, không trả tên nếu trùng số. Kiểm tra quyền truy cập, lấy lại đúng hồ sơ có một kết quả và ngăn tạo lượt tiếp nhận theo số trùng.
- Trên Edge, phản hồi tra cứu được mô phỏng về sai thứ tự. Chỉ kết quả mới được áp dụng. Đổi số điện thoại hoặc đóng hộp thoại xóa tên do tra cứu tự điền. Tên nhập thủ công không bị ghi đè. Khi chọn ẩn danh, biểu mẫu bỏ qua điện thoại và địa chỉ ẩn, máy chủ cũng không lưu các giá trị đó.
- Chạy lại bằng `node src/test/browser/ui.mjs --triage` và `node src/test/browser/ui.mjs --triage --mobile` với EDGE_TEST_PORT của hồ sơ thử và mẫu tạo bằng `-Dbrowser.fixtures=true`.
