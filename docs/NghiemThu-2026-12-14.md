# Đối chiếu VinhUniHospital ngày 14/12/2026

## Phạm vi và kết quả

- 39 controller của ASP.NET có tệp tương ứng ở Spring. Trong 144 cặp giao diện đã đối chiếu, 134 trang độc lập được mở trên hai máy chủ. Tám thành phần dùng chung và hai tệp không có action độc lập được liệt kê trong [bảng MVC](DoiChieuMVC.md).
- Bản đối chiếu tạm dùng các view và controller ASP.NET gốc. Môi trường thử bỏ bước ghi dữ liệu khi khởi động và chuỗi kết nối cố định, chỉ nhận GET và POST đăng nhập. Không sửa cây nguồn ASP.NET. Cả hai ứng dụng dùng HTTTBENHVIEN_SPRING_TEST khi so sánh.
- 19 cặp trang công khai và 120 cặp trang theo vai trò, có trang được kiểm tra với nhiều vai trò. Đã xác nhận đăng nhập với 9 vai trò nhân viên và bệnh nhân. Hình ảnh do Edge kết xuất từ HTML trả về và tài nguyên nội bộ, chặn tài nguyên bên ngoài. Không phát sinh giao dịch thanh toán thật.
- 117 kiểm thử đạt. Bài gọi cổng VNPay Sandbox được bỏ qua theo phạm vi hiện tại. Kiểm thử liên vai trò qua MockMvc và SQL Server được thực hiện riêng với việc mở trang bằng trình duyệt. Các trang tạo, sửa và xác nhận xóa được đối chiếu bằng GET. Không coi việc mở một trang là bằng chứng cho mọi tổ hợp nhập liệu.
- Máy chủ chính ở cổng 8081 kết nối HTTTBENHVIEN. Đã kiểm tra năm khóa ngoại phiếu thu và cột VitalSigns độ dài max. Không thêm bảng ở CSDL chính.

## Các sửa đổi đã xác minh

- Phiếu phát sinh dùng SQL Server với cấu trúc lấy từ script triển khai và hoàn tác sau kiểm thử. Hóa đơn gốc 250.000 đồng giữ nguyên. Giá trị thu cũ 25.000 đồng bị từ chối sau khi đổi số lượng. Phiếu 37.500 đồng chỉ thu một lần, trừ ba đơn vị từ mười còn bảy. Đổi giá trong danh mục sau khi thu không làm thay đổi phiếu in. Khi hủy đơn chưa thu, liên kết phiếu thử cũng bị xóa.
- Bảng điều khiển nhận đủ trạng thái đã thanh toán. Nhân viên cấp cứu vào trang chung như ASP.NET và có lối vào bàn cấp cứu. Liên kết thao tác nhanh tuân theo quyền hiện có. Lễ tân vẫn chỉ xem hóa đơn.
- Hai trang tài khoản đã phục hồi màu tiêu đề. 30 biểu mẫu chỉ hiện vùng thông báo lỗi khi có nội dung. Đổi chỉ định và sửa ghi chú không tính phí hai lần. Không cho sửa khi đã chốt. Xác nhận hàng loạt giữ nguyên phạm vi lịch từ hôm nay trở đi và đã hiển thị rõ phạm vi này.
- Các khác biệt được giữ lại gồm ảnh dự phòng nội bộ khi ảnh gốc thiếu, chữ cái tên bác sĩ thay dịch vụ ảnh bên ngoài, hiển thị đúng số lượng thay cho biểu thức Razor xuất thành chữ, và lọc nội dung giới thiệu phù hợp loại khoa. Razor có khối mô tả cận lâm sàng nằm ngoài nhánh điều kiện. Không lặp lại khối này cho khoa lâm sàng.

## In nhiều trang

Thử bố cục bằng cách nhân dòng mẫu và đánh dấu đầu cuối từng dòng. Các tổng số tiền trên mẫu kéo dài không phải phép thử tính tiền. Kiểm thử tính tiền dùng các giao dịch SQL riêng.

| Mẫu | Trang A4 | Dòng đủ và không bị chia đôi |
|---|---:|---:|
| PrintInvoice | 5 | 96/96 |
| PrintRequisition | 7 | 96/96 |
| PrintPrescription | 5 | 96/96 |

Tổng tiền đơn thuốc chỉ in một lần. Khối chữ ký đi cùng tổng tiền của phiếu chỉ định. Chỉ có máy in ảo nên chưa xác minh giấy in vật lý. Chạy lại với bộ mẫu trình duyệt và lệnh `node src/test/browser/audit.mjs --long-print`.

## Chi tiết từng cặp

Độ lệch là tỉ lệ điểm ảnh ở phần giao nhau có chênh lệch độ sáng từ 16 trên thang 255, làm tròn một chữ số. Cột chiều cao dùng pixel CSS. Con số phản ánh cả thay đổi do biểu đồ, menu co giãn và thời điểm tải trang. Giá trị nhỏ không chứng minh hai trang trùng tuyệt đối. Kết quả chụp trước lần làm rõ dòng mô tả phạm vi xác nhận lịch ở trang tiếp đón.

| Trang hoặc vai trò và màn hình | Cao ASP.NET / Spring | Lệch ảnh | Lỗi JS ghi nhận trên Spring |
|---|---:|---:|---:|
| About/CoSoVatChat | 2077 / 2248 | 15.8% | 0 |
| About/Index | 2051 / 2051 | 0.0% | 0 |
| About/LichSu | 2023 / 2023 | 0.0% | 0 |
| About/TamNhinSuMenh | 1920 / 1920 | 0.0% | 0 |
| Account/Login | 1551 / 1551 | 0.0% | 0 |
| Account/Register | 1601 / 1601 | 0.0% | 0 |
| Admin/Account/Login | 1425 / 950 | 0.0% | 0 |
| Contact/Index | 2007 / 2007 | 0.0% | 0 |
| Doctor/Index | 1144 / 1319 | 5.1% | 0 |
| Guide/BaoHiem | 1642 / 1642 | 0.0% | 0 |
| Guide/QuyTrinh | 1926 / 1926 | 0.0% | 0 |
| Guide/ThamNuoi | 1777 / 1777 | 0.0% | 0 |
| Home/Index | 6885 / 7000 | 5.7% | 0 |
| Home/Privacy | 950 / 950 | 0.0% | 0 |
| News/Index | 1527 / 1527 | 0.0% | 0 |
| Service/BangGia | 1334 / 1334 | 0.0% | 0 |
| Service/TamSoatUngThu | 1825 / 1825 | 0.0% | 0 |
| Service/TongQuat | 1772 / 1772 | 0.0% | 0 |
| Specialty/Index | 1244 / 1244 | 0.0% | 0 |
| Admin_Account | 1776 / 1776 | 0.0% | 0 |
| Admin_Account_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_Account_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_Account_Edit | 1536 / 1536 | 0.0% | 0 |
| Admin_Account_Profile | 1536 / 1536 | 0.0% | 0 |
| Admin_Appointment | 1536 / 1536 | 0.0% | 0 |
| Admin_Appointment_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_Appointment_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_Appointment_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_Appointment_Edit | 1536 / 1536 | 0.1% | 0 |
| Admin_Article | 1536 / 1536 | 0.0% | 0 |
| Admin_Article_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_Article_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_Article_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_Article_Edit | 1536 / 1536 | 0.0% | 0 |
| Admin_Bed | 1536 / 1536 | 0.0% | 0 |
| Admin_Bed_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_Bed_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_Bed_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_Bed_Edit | 1536 / 1536 | 0.0% | 0 |
| Admin_CashierWorkspace_PrintInvoice | 1084 / 1084 | 0.0% | 0 |
| Admin_Contact | 1536 / 1536 | 0.0% | 0 |
| Admin_Contact_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_Contact_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_Department | 1536 / 1536 | 0.0% | 0 |
| Admin_Department_Create | 1536 / 1536 | 3.0% | 0 |
| Admin_Department_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_Department_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_Department_Edit | 1536 / 1536 | 2.9% | 0 |
| Admin_DoctorSchedule | 1536 / 1536 | 7.5% | 0 |
| Admin_DoctorSchedule_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_DoctorSchedule_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_DoctorSchedule_Edit | 1536 / 1536 | 0.0% | 0 |
| Admin_DoctorWorkspace_PrintAdmissionSlip | 1118 / 1118 | 0.0% | 0 |
| Admin_DoctorWorkspace_PrintRequisition | 1050 / 1050 | 0.0% | 0 |
| Admin_Employee | 1842 / 1842 | 0.0% | 0 |
| Admin_Employee_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_Employee_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_Employee_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_Employee_Edit | 1536 / 1536 | 0.0% | 0 |
| Admin_FinancialReport | 1536 / 1536 | 17.1% | 0 |
| Admin_Home | 1603 / 1545 | 2.9% | 0 |
| Admin_IcdDictionary | 1536 / 1536 | 0.0% | 0 |
| Admin_IcdDictionary_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_IcdDictionary_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_IcdDictionary_Edit | 1536 / 1536 | 0.0% | 0 |
| Admin_Invoice | 1536 / 1536 | 0.0% | 0 |
| Admin_Invoice_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_Invoice_Delete | 1536 / 1536 | 0.1% | 0 |
| Admin_Invoice_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_Invoice_Edit | 1536 / 1536 | 0.0% | 0 |
| Admin_LabWorkspace_PrintResult | 950 / 950 | 0.0% | 0 |
| Admin_MedicalRecord | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalRecord_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalRecord_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalRecord_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalRecord_Edit | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalService | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalService_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalService_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalService_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalService_Edit | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalSupply | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalSupply_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalSupply_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalSupply_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_MedicalSupply_Edit | 1536 / 1536 | 0.0% | 0 |
| Admin_Medicine | 1536 / 1536 | 0.0% | 0 |
| Admin_Medicine_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_Medicine_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_Medicine_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_Medicine_Edit | 1536 / 1536 | 2.7% | 0 |
| Admin_Patient | 1536 / 1536 | 0.0% | 0 |
| Admin_Patient_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_Patient_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_Patient_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_Patient_Edit | 1536 / 1536 | 0.0% | 0 |
| Admin_PharmacyWorkspace_PrintPrescription | 950 / 950 | 0.0% | 0 |
| Admin_Prescription | 1536 / 1536 | 0.1% | 0 |
| Admin_Prescription_Create | 1536 / 1536 | 2.6% | 0 |
| Admin_Prescription_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_Prescription_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_Prescription_Edit | 1536 / 1536 | 2.6% | 0 |
| Admin_RecordService | 1536 / 1536 | 0.1% | 0 |
| Admin_RecordService_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_RecordService_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_RecordService_Details | 1536 / 1536 | 0.2% | 0 |
| Admin_RecordService_Edit | 1536 / 1536 | 0.0% | 0 |
| Admin_Room | 1536 / 1536 | 0.0% | 0 |
| Admin_Room_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_Room_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_Room_Details | 1536 / 1536 | 0.0% | 0 |
| Admin_Room_Edit | 1536 / 1536 | 0.0% | 0 |
| Admin_Shared_Error | 950 / 950 | 0.1% | 0 |
| Admin_WebMenu | 1536 / 1536 | 0.0% | 0 |
| Admin_WebMenu_Create | 1536 / 1536 | 0.0% | 0 |
| Admin_WebMenu_Delete | 1536 / 1536 | 0.0% | 0 |
| Admin_WebMenu_Edit | 1536 / 1536 | 0.0% | 0 |
| BacSi_DoctorSchedule_Personal | 950 / 950 | 0.0% | 0 |
| BacSi_DoctorWorkspace | 950 / 950 | 0.0% | 0 |
| BacSi_DoctorWorkspace_Examine | 1533 / 1533 | 16.6% | 0 |
| CapCuu_EmergencyWorkspace | 1121 / 1121 | 0.0% | 0 |
| CapCuu_EmergencyWorkspace_Examine | 1317 / 1317 | 1.3% | 0 |
| CapCuu_Home | 1603 / 1533 | 17.3% | 0 |
| DuocSi_PharmacyWorkspace | 950 / 950 | 4.5% | 0 |
| KeToan_CashierWorkspace | 950 / 950 | 4.0% | 0 |
| KeToan_FinancialReport | 1157 / 1158 | 0.3% | 0 |
| KyThuat_LabWorkspace | 950 / 950 | 1.8% | 0 |
| LeTan_Invoice | 950 / 950 | 2.6% | 0 |
| LeTan_ReceptionWorkspace | 950 / 950 | 3.3% | 0 |
| Nurse_Home | 1603 / 1545 | 5.1% | 0 |
| Patient_Booking | 2028 / 2028 | 0.0% | 0 |
| Patient_Doctor_Details | 1429 / 1429 | 3.3% | 0 |
| Patient_News_Details | 2143 / 2143 | 0.0% | 0 |
| Patient_Profile | 1788 / 1788 | 0.0% | 0 |
| Patient_Profile_Edit | 1620 / 1620 | 0.0% | 0 |
| Patient_Profile_MedicalHistory | 1258 / 1258 | 0.0% | 0 |
| Patient_Profile_RecordDetails | 2168 / 2168 | 0.0% | 0 |
| Patient_Specialty_Details | 2432 / 2042 | 3.8% | 0 |
| ThuNgan_CashierWorkspace | 950 / 950 | 3.7% | 0 |

## Bộ kiểm thử Spring

| Nhóm | Đạt | Bỏ qua |
|---|---:|---:|
| CashierWorkspaceTests | 6 | 0 |
| ClinicalCatalogScreenTests | 6 | 0 |
| ClinicalOrderDirectoryTests | 4 | 0 |
| DoctorScheduleTests | 3 | 0 |
| DoctorWorkspaceTests | 19 | 0 |
| EmergencyWorkspaceTests | 10 | 0 |
| HtttbenhvienApplicationTests | 1 | 0 |
| OutpatientJourneyTests | 1 | 0 |
| PatientDirectoryTests | 3 | 0 |
| PharmacyWorkspaceTests | 11 | 0 |
| PrescriptionPaymentFlowTests | 8 | 0 |
| PrescriptionSqlTests | 2 | 0 |
| PublicWebsiteTests | 5 | 0 |
| StaffDirectoryScreensTests | 7 | 0 |
| WorkspaceLoginTests | 15 | 0 |
| CatalogTests | 16 | 0 |
| VnPaySandboxTest | 0 | 1 |
