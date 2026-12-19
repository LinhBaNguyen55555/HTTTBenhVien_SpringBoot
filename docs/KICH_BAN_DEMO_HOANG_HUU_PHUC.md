# Kịch bản bảo vệ VinhUniHospital · Hoàng Hữu Phúc

**Thời lượng** 7 phút. Mục tiêu là chứng minh mỗi khoản được thu đúng một lần và chỉ trừ kho khi cấp phát thành công.

## Chuẩn bị

Dùng bản đã build theo [hướng dẫn](BAN_GIAO_TAI_CHINH_DUOC.md), tài khoản thử thu ngân, dược và kế toán trong các hồ sơ trình duyệt riêng. Chỉ dùng HTTTBENHVIEN_SPRING_TEST. Mở trước bốn PDF kiểm thử và báo cáo VNPay, che thông tin đăng nhập, không chiếu log thô. Chuẩn bị một hồ sơ giả mới có dịch vụ và một đơn thử còn hạn, đủ tồn. Nếu chưa có hồ sơ riêng, dùng PDF và kết quả kiểm thử, không sử dụng đơn thật hoặc giao dịch đã thu.

| Phút | Thao tác | Điều cần chứng minh |
|---|---|---|
| 0–1 | Mở thu ngân, tìm hồ sơ thử và xem chi tiết dòng khám, xét nghiệm, thuốc. Chỉ ra nhóm nợ cấp cứu. | Hóa đơn gắn với bệnh án và bệnh nhân. Phiếu báo thu chưa phải biên lai. |
| 1–2 | Nhập giảm trừ vượt tổng để minh họa kiểm tra. Trên hóa đơn mới dành riêng cho demo, chọn tiền mặt trong CSDL test một lần hoặc dùng bản in mẫu. | Phân biệt tổng, BHYT, giảm giá và thực thu. Mở biên lai sau thu, không gửi lại thao tác thu. |
| 2–3 | Mở lịch sử VNPay ở chế độ xem. Đối chiếu viện phí 452 và đơn 286 với bảng trong báo cáo. | IPN xử lý trước, callback sau trả 02. Mỗi mã đúng một dòng Paid. Không mở link thanh toán cũ, không quét QR hoặc gửi lại IPN. |
| 3–4 | Giải thích ca xét nghiệm 250.000đ đã thu, bác sĩ kê thêm thuốc 10.000đ. Xem chứng từ gốc và khoản thu thuốc riêng. | Không mở lại hóa đơn đã trả. Tiền thuốc có thời điểm và phương thức thu riêng. |
| 4–5 | Mở danh mục thuốc và vật tư, xem tồn, hạn dùng. So sánh đơn chưa cấp với phiếu xuất. Chỉ cấp phát trên fixture mới đã chuẩn bị, nếu có. | Nêu ví dụ tồn 8, cấp 2 còn 6. Thiếu một dòng thì rollback toàn đơn. Không cấp phát đơn 286 để minh họa. |
| 5–6 | Kế toán chọn Toàn thời gian, xem biểu đồ và chạy ReviewFinanceTest.sql. | Đối chiếu số hiện tại. Mốc trước demo là 780.000đ thực thu, 40.000đ công nợ. Nếu tạo thêm chứng từ, giải thích phần chênh theo khoản vừa thu. |
| 6–7 | So sánh menu từng vai trò và trình bày kết quả kiểm thử đồng thời. | Thu ngân không quản lý kho. Dược không vào báo cáo tài chính. Nêu giới hạn không giữ chỗ tồn và xử lý Review. |

## Câu hỏi dự kiến

**Tại sao ba giao dịch VNPay thành công trong khi chỉ trình bày hai?** Có một khoản lịch sử của lần nghiệm thu trước. Tổng VNPay toàn kỳ là 30.000đ, riêng hai giao dịch được chọn là 20.000đ.

**Vì sao đã thu tiền nhưng tồn chưa giảm?** Phiếu thu và cấp phát là hai sự kiện. Kho giảm khi nhà thuốc cấp phát thành công. Nếu tồn thay đổi hoặc thuốc hết hạn, dừng cấp và đối soát.

**Nếu mất mạng thì sao?** Dùng bản in và [bằng chứng ngày 18/12](HOAN_THANH_CONG_VIEC_HOANG_HUU_PHUC.md). Không thử thanh toán lại hoặc thay tunnel. Nếu chưa rõ kết quả, kiểm tra sổ giao dịch và đối chiếu với Merchant trước khi quyết định.
