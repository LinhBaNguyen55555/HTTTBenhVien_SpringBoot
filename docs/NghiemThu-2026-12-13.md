# Nghiệm thu Spring Boot ngày 13/12/2026

## Kết quả

- Đóng gói thành công. 113 bài kiểm thử nội bộ đạt, bỏ qua VnPaySandboxTest theo phạm vi yêu cầu. Kiểm thử nghiệp vụ dùng HTTTBENHVIEN_SPRING_TEST. Không chạy thao tác thu tiền hay xuất thuốc thử trên HTTTBENHVIEN.
- Đối chiếu 144 cặp tệp Razor và Thymeleaf theo [bảng đối chiếu](DoiChieuMVC.md). So sánh tên lớp CSS trong mã, rà ảnh thu nhỏ vùng đầu trang của các mẫu Spring và xem lại trang chủ sau hiệu ứng tải. Chênh lệch ở trang chuyên khoa do lớp động, ở nhà thuốc do biểu thức Razor. Đã bổ sung thông báo thiếu thông tin đăng nhập cho bệnh nhân.
- Edge trên 141 mẫu HTML gồm các biến thể, không phải 141 chức năng độc lập. Máy tính 1440 × 950 không ghi nhận tràn ngang, lỗi JavaScript hoặc thiếu tệp JS/CSS cục bộ. Điện thoại 390 × 844 đã thử 14 lượt chọn tab, 8 hộp thoại và sự kiện trên 181 trường. Đã kiểm tra riêng đăng nhập và mở lịch từ hồ sơ bác sĩ, chuyển người thân, đổi khoa và ngày khám.
- Các biểu mẫu trong trình duyệt dùng dữ liệu thử, chặn gửi ra ngoài. Danh sách giờ khám được mô phỏng, API thật được kiểm tra riêng bằng MockMvc. Đã thêm thông báo cho ca thiếu giờ và khi không tải được giờ.
- Luồng MockMvc với các phiên riêng đi từ bệnh nhân đăng ký, đặt lịch qua tiếp đón, bác sĩ, thu ngân, nhà thuốc đến bệnh nhân xem lại hồ sơ. Đã bổ sung xác nhận thu lại và cấp lại bị từ chối, một hóa đơn đã trả và tồn kho giảm đúng một lần. Có kiểm thử riêng về phân quyền, hủy lịch, chỉ định đã thanh toán, thiếu thuốc, cấp cứu, xét nghiệm và bảo vệ bản ghi có ràng buộc. Phần tách phiếu thuốc dùng mô phỏng theo bộ kiểm thử hiện có.
- Sáu mẫu in thử đều vừa một trang A4 với bộ dữ liệu hiện tại. Gồm phiếu báo thu, đơn thuốc, chỉ định cận lâm sàng, kết quả xét nghiệm, chỉ định nhập viện và báo cáo doanh thu. Đã bỏ menu và bộ lọc khỏi bản in doanh thu, xác nhận cả hai biểu đồ xuất hiện khi có giao dịch.
- Giới hạn xác minh gồm máy in vật lý, lệnh in nhiều trang với dữ liệu dài và so sánh từng điểm ảnh trên hai ứng dụng đang chạy. Máy chỉ có OneNote và Microsoft Print to PDF. ASP.NET được đọc từ mã nguồn, không khởi chạy. Kiểm tra giao diện và kiểm thử nghiệp vụ độc lập, chưa mô phỏng mọi tổ hợp người dùng.

## Kiểm tra biểu mẫu

Trong 254 lượt biểu mẫu, 42 lượt chưa hợp lệ lúc kiểm tra, gồm 41 lượt cũ và mẫu BookingDoctor. Sau khi điền dữ liệu thử, cả 42 đều đạt kiểm tra HTML của trình duyệt. Điều này không xác nhận máy chủ sẽ nhận mọi giá trị. Bảng ghi các trường ban đầu còn thiếu hoặc nhỏ hơn mức tối thiểu.

| Mẫu | Trường | Sau khi điền |
|---|---|---|
| Account_Login | PhoneNumber, Password | Đạt |
| Account_Register | Password, ConfirmPassword, terms | Đạt |
| Areas_Admin_Account_Create | EmpId, RoleName, Username, Password | Đạt |
| Areas_Admin_Account_Login | username, password | Đạt |
| Areas_Admin_Appointment_Create | PatientId, TimeSlot, Reason | Đạt |
| Areas_Admin_Appointment_Edit | TimeSlot | Đạt |
| Areas_Admin_Article_Create | Title, Category, Content | Đạt |
| Areas_Admin_Bed_Create | BedNumber, RoomID | Đạt |
| Areas_Admin_Department_Create | DeptName, DeptTypeID, Location | Đạt |
| Areas_Admin_DoctorWorkspace_Examine | MedicineIds[], Dosages[] | Đạt |
| Areas_Admin_DoctorWorkspace_Examine | ServiceId | Đạt |
| Areas_Admin_DoctorWorkspace_Examine | ServiceId | Đạt |
| Areas_Admin_EmergencyWorkspace_Examine | ServiceId | Đạt |
| Areas_Admin_EmergencyWorkspace_Examine | fullName | Đạt |
| Areas_Admin_EmergencyWorkspace_Examine | transferReason | Đạt |
| Areas_Admin_EmergencyWorkspace_Examine | targetHospital, transferReason | Đạt |
| Areas_Admin_EmergencyWorkspace_Examine | conclusion, dischargeNotes | Đạt |
| Areas_Admin_EmergencyWorkspace_Index | transferReason | Đạt |
| Areas_Admin_EmergencyWorkspace_Index | targetHospital, transferReason | Đạt |
| Areas_Admin_EmergencyWorkspace_Index | conclusion, dischargeNotes | Đạt |
| Areas_Admin_EmergencyWorkspace_Index | Age, TriageNotes | Đạt |
| Areas_Admin_EmergencyWorkspace_Index | notes | Đạt |
| Areas_Admin_Employee_Create | FullName, JobTitle | Đạt |
| Areas_Admin_Invoice_Create | PatientId, RecordId, ItemNames | Đạt |
| Areas_Admin_MedicalRecord_Create | PatientId, DoctorId, Symptoms, Diagnosis | Đạt |
| Areas_Admin_MedicalService_Create | BasePrice (dưới mức tối thiểu) | Đạt |
| Areas_Admin_MedicalSupply_Create | SupplyName | Đạt |
| Areas_Admin_Medicine_Create | MedicineName, Price, StockQuantity | Đạt |
| Areas_Admin_Patient_Create | CitizenId, Dob, Phone | Đạt |
| Areas_Admin_Prescription_Create | RecordId, DoctorId, MedicineIds | Đạt |
| Areas_Admin_ReceptionWorkspace_Index | doctorId | Đạt |
| Areas_Admin_ReceptionWorkspace_Index | FullName, PhoneNumber, DateOfBirth, DoctorId | Đạt |
| Areas_Admin_RecordService_Create | RecordId, ServiceId, DoctorId | Đạt |
| Areas_Admin_Room_Create | RoomNumber | Đạt |
| Areas_Admin_WebMenu_Create | MenuName, MenuUrl | Đạt |
| BookingDoctor | AppDate, TimeSlot | Đạt |
| Booking_Index | Patient.Phone, AppDate (dưới mức tối thiểu) | Đạt |
| Contact_Index | FullName, Email, Subject, MessageContent | Đạt |
| DoctorQR | MedicineIds[], Dosages[] | Đạt |
| DoctorQR | ServiceId | Đạt |
| DoctorQR | ServiceId | Đạt |
| catalog_form | MedicineName, Price, StockQuantity | Đạt |

## Chạy lại

Trong môi trường SQL kiểm thử, chạy `./mvnw.cmd "-Dbrowser.fixtures=true" clean package`. Dùng hồ sơ Edge thử riêng trên loopback và đặt EDGE_TEST_PORT bằng cổng gỡ lỗi. Chạy `node src/test/browser/audit.mjs`, `node src/test/browser/ui.mjs --mobile` và `node src/test/browser/ui.mjs --booking --mobile`. Ảnh, PDF và kết quả tạm nằm trong target/audit và được dọn bởi Maven clean.
