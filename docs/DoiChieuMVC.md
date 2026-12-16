# Đối chiếu ASP.NET Core MVC và Spring Boot

Ngày 12/12/2026. Phạm vi gồm các file Razor trong Views và Areas/Admin/Views, trừ _ViewStart và _ViewImports. Các đường dẫn Spring tính từ src/main/resources/templates.

Đã đối chiếu **144** cặp file. Spring đã trả HTML thành công trong MockMvc cho **134** tên view độc lập. Bộ kiểm thử có **113** lượt đạt.

## Cách đọc kết quả

- **Đã dựng** nghĩa là có ít nhất một phản hồi HTML 2xx trong bộ kiểm thử. Các phép kiểm tra cấu trúc tìm ID trùng, form POST thiếu trường CSRF, đường dẫn chứa /null và thuộc tính liên kết Thymeleaf chưa xử lý. Kết quả không chứng minh mọi nhánh dữ liệu, mọi thao tác JavaScript hoặc độ giống từng điểm ảnh.
- **Thành phần** gồm bố cục, menu, thẻ phân loại cấp cứu và các phần dùng chung. Chúng được đối chiếu ở mức file, không tính như trang độc lập.
- **Không có action** là mẫu có trong dự án ASP.NET nhưng HomeController của khu quản trị không có action tương ứng.
- Các giao dịch thử dùng HTTTBENHVIEN_SPRING_TEST và hoàn tác. Phần lưu phiếu thuốc riêng được mô phỏng. Không tạo phiếu thu thật hay thực hiện giao dịch VNPay thật.

## Các điểm đã kiểm tra

- Đăng nhập theo 9 vai trò nhân viên, mở các liên kết menu được dựng và kiểm tra chặn truy cập trái vai trò. Lễ tân chỉ xem danh sách và chi tiết hóa đơn.
- Đặt lịch, tiếp nhận, khám, chọn ICD, kê đơn, thu ngân, trừ kho và hiển thị bệnh án trong tài khoản bệnh nhân. Luồng có xét nghiệm và cấp cứu được kiểm tra riêng.
- Đơn thuốc phát sinh sau khi thu tiền được tách khỏi hóa đơn gốc cả ở bàn khám và danh mục đơn thuốc. Kiểm tra việc sửa, hủy trước khi thu và giữ đơn giá trên phiếu đã thu.
- Giữ thay đổi đã duyệt về quyền hóa đơn, phiếu thu thuốc và cột VitalSigns. Không gửi lại mật khẩu cũ trong form sửa tài khoản. Các trang xóa liên hệ và hóa đơn gửi khóa id theo tham số của Spring.

## Danh sách màn hình

| ASP.NET | Spring Boot | Kiểm tra |
|---|---|---|
| Views/About/CoSoVatChat.cshtml | [About/CoSoVatChat.html](../src/main/resources/templates/About/CoSoVatChat.html) | Đã dựng |
| Views/About/Index.cshtml | [About/Index.html](../src/main/resources/templates/About/Index.html) | Đã dựng |
| Views/About/LichSu.cshtml | [About/LichSu.html](../src/main/resources/templates/About/LichSu.html) | Đã dựng |
| Views/About/TamNhinSuMenh.cshtml | [About/TamNhinSuMenh.html](../src/main/resources/templates/About/TamNhinSuMenh.html) | Đã dựng |
| Views/Account/Login.cshtml | [Account/Login.html](../src/main/resources/templates/Account/Login.html) | Đã dựng |
| Views/Account/Register.cshtml | [Account/Register.html](../src/main/resources/templates/Account/Register.html) | Đã dựng |
| Areas/Admin/Views/Account/Create.cshtml | [Areas/Admin/Account/Create.html](../src/main/resources/templates/Areas/Admin/Account/Create.html) | Đã dựng |
| Areas/Admin/Views/Account/Delete.cshtml | [Areas/Admin/Account/Delete.html](../src/main/resources/templates/Areas/Admin/Account/Delete.html) | Đã dựng |
| Areas/Admin/Views/Account/Edit.cshtml | [Areas/Admin/Account/Edit.html](../src/main/resources/templates/Areas/Admin/Account/Edit.html) | Đã dựng |
| Areas/Admin/Views/Account/Index.cshtml | [Areas/Admin/Account/Index.html](../src/main/resources/templates/Areas/Admin/Account/Index.html) | Đã dựng |
| Areas/Admin/Views/Account/Login.cshtml | [Areas/Admin/Account/Login.html](../src/main/resources/templates/Areas/Admin/Account/Login.html) | Đã dựng |
| Areas/Admin/Views/Account/Profile.cshtml | [Areas/Admin/Account/Profile.html](../src/main/resources/templates/Areas/Admin/Account/Profile.html) | Đã dựng |
| Areas/Admin/Views/Appointment/Create.cshtml | [Areas/Admin/Appointment/Create.html](../src/main/resources/templates/Areas/Admin/Appointment/Create.html) | Đã dựng |
| Areas/Admin/Views/Appointment/Delete.cshtml | [Areas/Admin/Appointment/Delete.html](../src/main/resources/templates/Areas/Admin/Appointment/Delete.html) | Đã dựng |
| Areas/Admin/Views/Appointment/Details.cshtml | [Areas/Admin/Appointment/Details.html](../src/main/resources/templates/Areas/Admin/Appointment/Details.html) | Đã dựng |
| Areas/Admin/Views/Appointment/Edit.cshtml | [Areas/Admin/Appointment/Edit.html](../src/main/resources/templates/Areas/Admin/Appointment/Edit.html) | Đã dựng |
| Areas/Admin/Views/Appointment/Index.cshtml | [Areas/Admin/Appointment/Index.html](../src/main/resources/templates/Areas/Admin/Appointment/Index.html) | Đã dựng |
| Areas/Admin/Views/Article/Create.cshtml | [Areas/Admin/Article/Create.html](../src/main/resources/templates/Areas/Admin/Article/Create.html) | Đã dựng |
| Areas/Admin/Views/Article/Delete.cshtml | [Areas/Admin/Article/Delete.html](../src/main/resources/templates/Areas/Admin/Article/Delete.html) | Đã dựng |
| Areas/Admin/Views/Article/Details.cshtml | [Areas/Admin/Article/Details.html](../src/main/resources/templates/Areas/Admin/Article/Details.html) | Đã dựng |
| Areas/Admin/Views/Article/Edit.cshtml | [Areas/Admin/Article/Edit.html](../src/main/resources/templates/Areas/Admin/Article/Edit.html) | Đã dựng |
| Areas/Admin/Views/Article/Index.cshtml | [Areas/Admin/Article/Index.html](../src/main/resources/templates/Areas/Admin/Article/Index.html) | Đã dựng |
| Areas/Admin/Views/Bed/Create.cshtml | [Areas/Admin/Bed/Create.html](../src/main/resources/templates/Areas/Admin/Bed/Create.html) | Đã dựng |
| Areas/Admin/Views/Bed/Delete.cshtml | [Areas/Admin/Bed/Delete.html](../src/main/resources/templates/Areas/Admin/Bed/Delete.html) | Đã dựng |
| Areas/Admin/Views/Bed/Details.cshtml | [Areas/Admin/Bed/Details.html](../src/main/resources/templates/Areas/Admin/Bed/Details.html) | Đã dựng |
| Areas/Admin/Views/Bed/Edit.cshtml | [Areas/Admin/Bed/Edit.html](../src/main/resources/templates/Areas/Admin/Bed/Edit.html) | Đã dựng |
| Areas/Admin/Views/Bed/Index.cshtml | [Areas/Admin/Bed/Index.html](../src/main/resources/templates/Areas/Admin/Bed/Index.html) | Đã dựng |
| Areas/Admin/Views/CashierWorkspace/Index.cshtml | [Areas/Admin/CashierWorkspace/Index.html](../src/main/resources/templates/Areas/Admin/CashierWorkspace/Index.html) | Đã dựng |
| Areas/Admin/Views/CashierWorkspace/PrintInvoice.cshtml | [Areas/Admin/CashierWorkspace/PrintInvoice.html](../src/main/resources/templates/Areas/Admin/CashierWorkspace/PrintInvoice.html) | Đã dựng |
| Areas/Admin/Views/Contact/Delete.cshtml | [Areas/Admin/Contact/Delete.html](../src/main/resources/templates/Areas/Admin/Contact/Delete.html) | Đã dựng |
| Areas/Admin/Views/Contact/Details.cshtml | [Areas/Admin/Contact/Details.html](../src/main/resources/templates/Areas/Admin/Contact/Details.html) | Đã dựng |
| Areas/Admin/Views/Contact/Index.cshtml | [Areas/Admin/Contact/Index.html](../src/main/resources/templates/Areas/Admin/Contact/Index.html) | Đã dựng |
| Areas/Admin/Views/Department/Create.cshtml | [Areas/Admin/Department/Create.html](../src/main/resources/templates/Areas/Admin/Department/Create.html) | Đã dựng |
| Areas/Admin/Views/Department/Delete.cshtml | [Areas/Admin/Department/Delete.html](../src/main/resources/templates/Areas/Admin/Department/Delete.html) | Đã dựng |
| Areas/Admin/Views/Department/Details.cshtml | [Areas/Admin/Department/Details.html](../src/main/resources/templates/Areas/Admin/Department/Details.html) | Đã dựng |
| Areas/Admin/Views/Department/Edit.cshtml | [Areas/Admin/Department/Edit.html](../src/main/resources/templates/Areas/Admin/Department/Edit.html) | Đã dựng |
| Areas/Admin/Views/Department/Index.cshtml | [Areas/Admin/Department/Index.html](../src/main/resources/templates/Areas/Admin/Department/Index.html) | Đã dựng |
| Areas/Admin/Views/DoctorSchedule/Create.cshtml | [Areas/Admin/DoctorSchedule/Create.html](../src/main/resources/templates/Areas/Admin/DoctorSchedule/Create.html) | Đã dựng |
| Areas/Admin/Views/DoctorSchedule/Delete.cshtml | [Areas/Admin/DoctorSchedule/Delete.html](../src/main/resources/templates/Areas/Admin/DoctorSchedule/Delete.html) | Đã dựng |
| Areas/Admin/Views/DoctorSchedule/Edit.cshtml | [Areas/Admin/DoctorSchedule/Edit.html](../src/main/resources/templates/Areas/Admin/DoctorSchedule/Edit.html) | Đã dựng |
| Areas/Admin/Views/DoctorSchedule/Index.cshtml | [Areas/Admin/DoctorSchedule/Index.html](../src/main/resources/templates/Areas/Admin/DoctorSchedule/Index.html) | Đã dựng |
| Areas/Admin/Views/DoctorSchedule/Personal.cshtml | [Areas/Admin/DoctorSchedule/Personal.html](../src/main/resources/templates/Areas/Admin/DoctorSchedule/Personal.html) | Đã dựng |
| Areas/Admin/Views/DoctorWorkspace/Examine.cshtml | [Areas/Admin/DoctorWorkspace/Examine.html](../src/main/resources/templates/Areas/Admin/DoctorWorkspace/Examine.html) | Đã dựng |
| Areas/Admin/Views/DoctorWorkspace/Index.cshtml | [Areas/Admin/DoctorWorkspace/Index.html](../src/main/resources/templates/Areas/Admin/DoctorWorkspace/Index.html) | Đã dựng |
| Areas/Admin/Views/DoctorWorkspace/PrintAdmissionSlip.cshtml | [Areas/Admin/DoctorWorkspace/PrintAdmissionSlip.html](../src/main/resources/templates/Areas/Admin/DoctorWorkspace/PrintAdmissionSlip.html) | Đã dựng |
| Areas/Admin/Views/DoctorWorkspace/PrintRequisition.cshtml | [Areas/Admin/DoctorWorkspace/PrintRequisition.html](../src/main/resources/templates/Areas/Admin/DoctorWorkspace/PrintRequisition.html) | Đã dựng |
| Areas/Admin/Views/EmergencyWorkspace/Examine.cshtml | [Areas/Admin/EmergencyWorkspace/Examine.html](../src/main/resources/templates/Areas/Admin/EmergencyWorkspace/Examine.html) | Đã dựng |
| Areas/Admin/Views/EmergencyWorkspace/Index.cshtml | [Areas/Admin/EmergencyWorkspace/Index.html](../src/main/resources/templates/Areas/Admin/EmergencyWorkspace/Index.html) | Đã dựng |
| Areas/Admin/Views/EmergencyWorkspace/_TriageCard.cshtml | [Areas/Admin/EmergencyWorkspace/_TriageCard.html](../src/main/resources/templates/Areas/Admin/EmergencyWorkspace/_TriageCard.html) | Thành phần |
| Areas/Admin/Views/Employee/Create.cshtml | [Areas/Admin/Employee/Create.html](../src/main/resources/templates/Areas/Admin/Employee/Create.html) | Đã dựng |
| Areas/Admin/Views/Employee/Delete.cshtml | [Areas/Admin/Employee/Delete.html](../src/main/resources/templates/Areas/Admin/Employee/Delete.html) | Đã dựng |
| Areas/Admin/Views/Employee/Details.cshtml | [Areas/Admin/Employee/Details.html](../src/main/resources/templates/Areas/Admin/Employee/Details.html) | Đã dựng |
| Areas/Admin/Views/Employee/Edit.cshtml | [Areas/Admin/Employee/Edit.html](../src/main/resources/templates/Areas/Admin/Employee/Edit.html) | Đã dựng |
| Areas/Admin/Views/Employee/Index.cshtml | [Areas/Admin/Employee/Index.html](../src/main/resources/templates/Areas/Admin/Employee/Index.html) | Đã dựng |
| Areas/Admin/Views/FinancialReport/Index.cshtml | [Areas/Admin/FinancialReport/Index.html](../src/main/resources/templates/Areas/Admin/FinancialReport/Index.html) | Đã dựng |
| Areas/Admin/Views/Home/Index.cshtml | [Areas/Admin/Home/Index.html](../src/main/resources/templates/Areas/Admin/Home/Index.html) | Đã dựng |
| Areas/Admin/Views/Home/Privacy.cshtml | [Areas/Admin/Home/Privacy.html](../src/main/resources/templates/Areas/Admin/Home/Privacy.html) | Không có action |
| Areas/Admin/Views/IcdDictionary/Create.cshtml | [Areas/Admin/IcdDictionary/Create.html](../src/main/resources/templates/Areas/Admin/IcdDictionary/Create.html) | Đã dựng |
| Areas/Admin/Views/IcdDictionary/Delete.cshtml | [Areas/Admin/IcdDictionary/Delete.html](../src/main/resources/templates/Areas/Admin/IcdDictionary/Delete.html) | Đã dựng |
| Areas/Admin/Views/IcdDictionary/Edit.cshtml | [Areas/Admin/IcdDictionary/Edit.html](../src/main/resources/templates/Areas/Admin/IcdDictionary/Edit.html) | Đã dựng |
| Areas/Admin/Views/IcdDictionary/Index.cshtml | [Areas/Admin/IcdDictionary/Index.html](../src/main/resources/templates/Areas/Admin/IcdDictionary/Index.html) | Đã dựng |
| Areas/Admin/Views/Invoice/Create.cshtml | [Areas/Admin/Invoice/Create.html](../src/main/resources/templates/Areas/Admin/Invoice/Create.html) | Đã dựng |
| Areas/Admin/Views/Invoice/Delete.cshtml | [Areas/Admin/Invoice/Delete.html](../src/main/resources/templates/Areas/Admin/Invoice/Delete.html) | Đã dựng |
| Areas/Admin/Views/Invoice/Details.cshtml | [Areas/Admin/Invoice/Details.html](../src/main/resources/templates/Areas/Admin/Invoice/Details.html) | Đã dựng |
| Areas/Admin/Views/Invoice/Edit.cshtml | [Areas/Admin/Invoice/Edit.html](../src/main/resources/templates/Areas/Admin/Invoice/Edit.html) | Đã dựng |
| Areas/Admin/Views/Invoice/Index.cshtml | [Areas/Admin/Invoice/Index.html](../src/main/resources/templates/Areas/Admin/Invoice/Index.html) | Đã dựng |
| Areas/Admin/Views/LabWorkspace/Index.cshtml | [Areas/Admin/LabWorkspace/Index.html](../src/main/resources/templates/Areas/Admin/LabWorkspace/Index.html) | Đã dựng |
| Areas/Admin/Views/LabWorkspace/PrintResult.cshtml | [Areas/Admin/LabWorkspace/PrintResult.html](../src/main/resources/templates/Areas/Admin/LabWorkspace/PrintResult.html) | Đã dựng |
| Areas/Admin/Views/MedicalRecord/Create.cshtml | [Areas/Admin/MedicalRecord/Create.html](../src/main/resources/templates/Areas/Admin/MedicalRecord/Create.html) | Đã dựng |
| Areas/Admin/Views/MedicalRecord/Delete.cshtml | [Areas/Admin/MedicalRecord/Delete.html](../src/main/resources/templates/Areas/Admin/MedicalRecord/Delete.html) | Đã dựng |
| Areas/Admin/Views/MedicalRecord/Details.cshtml | [Areas/Admin/MedicalRecord/Details.html](../src/main/resources/templates/Areas/Admin/MedicalRecord/Details.html) | Đã dựng |
| Areas/Admin/Views/MedicalRecord/Edit.cshtml | [Areas/Admin/MedicalRecord/Edit.html](../src/main/resources/templates/Areas/Admin/MedicalRecord/Edit.html) | Đã dựng |
| Areas/Admin/Views/MedicalRecord/Index.cshtml | [Areas/Admin/MedicalRecord/Index.html](../src/main/resources/templates/Areas/Admin/MedicalRecord/Index.html) | Đã dựng |
| Areas/Admin/Views/MedicalService/Create.cshtml | [Areas/Admin/MedicalService/Create.html](../src/main/resources/templates/Areas/Admin/MedicalService/Create.html) | Đã dựng |
| Areas/Admin/Views/MedicalService/Delete.cshtml | [Areas/Admin/MedicalService/Delete.html](../src/main/resources/templates/Areas/Admin/MedicalService/Delete.html) | Đã dựng |
| Areas/Admin/Views/MedicalService/Details.cshtml | [Areas/Admin/MedicalService/Details.html](../src/main/resources/templates/Areas/Admin/MedicalService/Details.html) | Đã dựng |
| Areas/Admin/Views/MedicalService/Edit.cshtml | [Areas/Admin/MedicalService/Edit.html](../src/main/resources/templates/Areas/Admin/MedicalService/Edit.html) | Đã dựng |
| Areas/Admin/Views/MedicalService/Index.cshtml | [Areas/Admin/MedicalService/Index.html](../src/main/resources/templates/Areas/Admin/MedicalService/Index.html) | Đã dựng |
| Areas/Admin/Views/MedicalSupply/Create.cshtml | [Areas/Admin/MedicalSupply/Create.html](../src/main/resources/templates/Areas/Admin/MedicalSupply/Create.html) | Đã dựng |
| Areas/Admin/Views/MedicalSupply/Delete.cshtml | [Areas/Admin/MedicalSupply/Delete.html](../src/main/resources/templates/Areas/Admin/MedicalSupply/Delete.html) | Đã dựng |
| Areas/Admin/Views/MedicalSupply/Details.cshtml | [Areas/Admin/MedicalSupply/Details.html](../src/main/resources/templates/Areas/Admin/MedicalSupply/Details.html) | Đã dựng |
| Areas/Admin/Views/MedicalSupply/Edit.cshtml | [Areas/Admin/MedicalSupply/Edit.html](../src/main/resources/templates/Areas/Admin/MedicalSupply/Edit.html) | Đã dựng |
| Areas/Admin/Views/MedicalSupply/Index.cshtml | [Areas/Admin/MedicalSupply/Index.html](../src/main/resources/templates/Areas/Admin/MedicalSupply/Index.html) | Đã dựng |
| Areas/Admin/Views/Medicine/Create.cshtml | [Areas/Admin/Medicine/Create.html](../src/main/resources/templates/Areas/Admin/Medicine/Create.html) | Đã dựng |
| Areas/Admin/Views/Medicine/Delete.cshtml | [Areas/Admin/Medicine/Delete.html](../src/main/resources/templates/Areas/Admin/Medicine/Delete.html) | Đã dựng |
| Areas/Admin/Views/Medicine/Details.cshtml | [Areas/Admin/Medicine/Details.html](../src/main/resources/templates/Areas/Admin/Medicine/Details.html) | Đã dựng |
| Areas/Admin/Views/Medicine/Edit.cshtml | [Areas/Admin/Medicine/Edit.html](../src/main/resources/templates/Areas/Admin/Medicine/Edit.html) | Đã dựng |
| Areas/Admin/Views/Medicine/Index.cshtml | [Areas/Admin/Medicine/Index.html](../src/main/resources/templates/Areas/Admin/Medicine/Index.html) | Đã dựng |
| Areas/Admin/Views/Patient/Create.cshtml | [Areas/Admin/Patient/Create.html](../src/main/resources/templates/Areas/Admin/Patient/Create.html) | Đã dựng |
| Areas/Admin/Views/Patient/Delete.cshtml | [Areas/Admin/Patient/Delete.html](../src/main/resources/templates/Areas/Admin/Patient/Delete.html) | Đã dựng |
| Areas/Admin/Views/Patient/Details.cshtml | [Areas/Admin/Patient/Details.html](../src/main/resources/templates/Areas/Admin/Patient/Details.html) | Đã dựng |
| Areas/Admin/Views/Patient/Edit.cshtml | [Areas/Admin/Patient/Edit.html](../src/main/resources/templates/Areas/Admin/Patient/Edit.html) | Đã dựng |
| Areas/Admin/Views/Patient/Index.cshtml | [Areas/Admin/Patient/Index.html](../src/main/resources/templates/Areas/Admin/Patient/Index.html) | Đã dựng |
| Areas/Admin/Views/PharmacyWorkspace/Index.cshtml | [Areas/Admin/PharmacyWorkspace/Index.html](../src/main/resources/templates/Areas/Admin/PharmacyWorkspace/Index.html) | Đã dựng |
| Areas/Admin/Views/PharmacyWorkspace/PrintPrescription.cshtml | [Areas/Admin/PharmacyWorkspace/PrintPrescription.html](../src/main/resources/templates/Areas/Admin/PharmacyWorkspace/PrintPrescription.html) | Đã dựng |
| Areas/Admin/Views/Prescription/Create.cshtml | [Areas/Admin/Prescription/Create.html](../src/main/resources/templates/Areas/Admin/Prescription/Create.html) | Đã dựng |
| Areas/Admin/Views/Prescription/Delete.cshtml | [Areas/Admin/Prescription/Delete.html](../src/main/resources/templates/Areas/Admin/Prescription/Delete.html) | Đã dựng |
| Areas/Admin/Views/Prescription/Details.cshtml | [Areas/Admin/Prescription/Details.html](../src/main/resources/templates/Areas/Admin/Prescription/Details.html) | Đã dựng |
| Areas/Admin/Views/Prescription/Edit.cshtml | [Areas/Admin/Prescription/Edit.html](../src/main/resources/templates/Areas/Admin/Prescription/Edit.html) | Đã dựng |
| Areas/Admin/Views/Prescription/Index.cshtml | [Areas/Admin/Prescription/Index.html](../src/main/resources/templates/Areas/Admin/Prescription/Index.html) | Đã dựng |
| Areas/Admin/Views/ReceptionWorkspace/Index.cshtml | [Areas/Admin/ReceptionWorkspace/Index.html](../src/main/resources/templates/Areas/Admin/ReceptionWorkspace/Index.html) | Đã dựng |
| Areas/Admin/Views/RecordService/Create.cshtml | [Areas/Admin/RecordService/Create.html](../src/main/resources/templates/Areas/Admin/RecordService/Create.html) | Đã dựng |
| Areas/Admin/Views/RecordService/Delete.cshtml | [Areas/Admin/RecordService/Delete.html](../src/main/resources/templates/Areas/Admin/RecordService/Delete.html) | Đã dựng |
| Areas/Admin/Views/RecordService/Details.cshtml | [Areas/Admin/RecordService/Details.html](../src/main/resources/templates/Areas/Admin/RecordService/Details.html) | Đã dựng |
| Areas/Admin/Views/RecordService/Edit.cshtml | [Areas/Admin/RecordService/Edit.html](../src/main/resources/templates/Areas/Admin/RecordService/Edit.html) | Đã dựng |
| Areas/Admin/Views/RecordService/Index.cshtml | [Areas/Admin/RecordService/Index.html](../src/main/resources/templates/Areas/Admin/RecordService/Index.html) | Đã dựng |
| Areas/Admin/Views/Room/Create.cshtml | [Areas/Admin/Room/Create.html](../src/main/resources/templates/Areas/Admin/Room/Create.html) | Đã dựng |
| Areas/Admin/Views/Room/Delete.cshtml | [Areas/Admin/Room/Delete.html](../src/main/resources/templates/Areas/Admin/Room/Delete.html) | Đã dựng |
| Areas/Admin/Views/Room/Details.cshtml | [Areas/Admin/Room/Details.html](../src/main/resources/templates/Areas/Admin/Room/Details.html) | Đã dựng |
| Areas/Admin/Views/Room/Edit.cshtml | [Areas/Admin/Room/Edit.html](../src/main/resources/templates/Areas/Admin/Room/Edit.html) | Đã dựng |
| Areas/Admin/Views/Room/Index.cshtml | [Areas/Admin/Room/Index.html](../src/main/resources/templates/Areas/Admin/Room/Index.html) | Đã dựng |
| Areas/Admin/Views/Shared/Error.cshtml | [Areas/Admin/Shared/Error.html](../src/main/resources/templates/Areas/Admin/Shared/Error.html) | Không có action |
| Areas/Admin/Views/Shared/_Layout.cshtml | [Areas/Admin/Shared/_Layout.html](../src/main/resources/templates/Areas/Admin/Shared/_Layout.html) | Thành phần |
| Areas/Admin/Views/Shared/_ValidationScriptsPartial.cshtml | [Areas/Admin/Shared/_ValidationScriptsPartial.html](../src/main/resources/templates/Areas/Admin/Shared/_ValidationScriptsPartial.html) | Thành phần |
| Areas/Admin/Views/WebMenu/Create.cshtml | [Areas/Admin/WebMenu/Create.html](../src/main/resources/templates/Areas/Admin/WebMenu/Create.html) | Đã dựng |
| Areas/Admin/Views/WebMenu/Delete.cshtml | [Areas/Admin/WebMenu/Delete.html](../src/main/resources/templates/Areas/Admin/WebMenu/Delete.html) | Đã dựng |
| Areas/Admin/Views/WebMenu/Edit.cshtml | [Areas/Admin/WebMenu/Edit.html](../src/main/resources/templates/Areas/Admin/WebMenu/Edit.html) | Đã dựng |
| Areas/Admin/Views/WebMenu/Index.cshtml | [Areas/Admin/WebMenu/Index.html](../src/main/resources/templates/Areas/Admin/WebMenu/Index.html) | Đã dựng |
| Views/Booking/Index.cshtml | [Booking/Index.html](../src/main/resources/templates/Booking/Index.html) | Đã dựng |
| Views/Contact/Index.cshtml | [Contact/Index.html](../src/main/resources/templates/Contact/Index.html) | Đã dựng |
| Views/Doctor/Details.cshtml | [Doctor/Details.html](../src/main/resources/templates/Doctor/Details.html) | Đã dựng |
| Views/Doctor/Index.cshtml | [Doctor/Index.html](../src/main/resources/templates/Doctor/Index.html) | Đã dựng |
| Views/Guide/BaoHiem.cshtml | [Guide/BaoHiem.html](../src/main/resources/templates/Guide/BaoHiem.html) | Đã dựng |
| Views/Guide/QuyTrinh.cshtml | [Guide/QuyTrinh.html](../src/main/resources/templates/Guide/QuyTrinh.html) | Đã dựng |
| Views/Guide/ThamNuoi.cshtml | [Guide/ThamNuoi.html](../src/main/resources/templates/Guide/ThamNuoi.html) | Đã dựng |
| Views/Home/Index.cshtml | [Home/Index.html](../src/main/resources/templates/Home/Index.html) | Đã dựng |
| Views/Home/Privacy.cshtml | [Home/Privacy.html](../src/main/resources/templates/Home/Privacy.html) | Đã dựng |
| Views/News/Details.cshtml | [News/Details.html](../src/main/resources/templates/News/Details.html) | Đã dựng |
| Views/News/Index.cshtml | [News/Index.html](../src/main/resources/templates/News/Index.html) | Đã dựng |
| Views/Profile/Edit.cshtml | [Profile/Edit.html](../src/main/resources/templates/Profile/Edit.html) | Đã dựng |
| Views/Profile/Index.cshtml | [Profile/Index.html](../src/main/resources/templates/Profile/Index.html) | Đã dựng |
| Views/Profile/MedicalHistory.cshtml | [Profile/MedicalHistory.html](../src/main/resources/templates/Profile/MedicalHistory.html) | Đã dựng |
| Views/Profile/RecordDetails.cshtml | [Profile/RecordDetails.html](../src/main/resources/templates/Profile/RecordDetails.html) | Đã dựng |
| Views/Service/BangGia.cshtml | [Service/BangGia.html](../src/main/resources/templates/Service/BangGia.html) | Đã dựng |
| Views/Service/TamSoatUngThu.cshtml | [Service/TamSoatUngThu.html](../src/main/resources/templates/Service/TamSoatUngThu.html) | Đã dựng |
| Views/Service/TongQuat.cshtml | [Service/TongQuat.html](../src/main/resources/templates/Service/TongQuat.html) | Đã dựng |
| Views/Shared/Components/DoctorAvatar/Default.cshtml | [Shared/Components/DoctorAvatar/Default.html](../src/main/resources/templates/Shared/Components/DoctorAvatar/Default.html) | Thành phần |
| Views/Shared/Components/MainMenu/Default.cshtml | [Shared/Components/MainMenu/Default.html](../src/main/resources/templates/Shared/Components/MainMenu/Default.html) | Thành phần |
| Views/Shared/Error.cshtml | [Shared/Error.html](../src/main/resources/templates/Shared/Error.html) | Đã dựng |
| Views/Shared/_ChatbotWidget.cshtml | [Shared/_ChatbotWidget.html](../src/main/resources/templates/Shared/_ChatbotWidget.html) | Thành phần |
| Views/Shared/_Layout.cshtml | [Shared/_Layout.html](../src/main/resources/templates/Shared/_Layout.html) | Thành phần |
| Views/Shared/_ValidationScriptsPartial.cshtml | [Shared/_ValidationScriptsPartial.html](../src/main/resources/templates/Shared/_ValidationScriptsPartial.html) | Thành phần |
| Views/Specialty/Details.cshtml | [Specialty/Details.html](../src/main/resources/templates/Specialty/Details.html) | Đã dựng |
| Views/Specialty/Index.cshtml | [Specialty/Index.html](../src/main/resources/templates/Specialty/Index.html) | Đã dựng |
