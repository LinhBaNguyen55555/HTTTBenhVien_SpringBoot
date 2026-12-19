# Bàn giao tài chính và dược VinhUniHospital

**Người thực hiện** Hoàng Hữu Phúc · **Ngày kiểm tra** 19/12/2026 · **Phạm vi** Windows, Sandbox và HTTTBENHVIEN_SPRING_TEST.

## 1. Chuẩn bị trên máy trưởng nhóm

Dùng JDK 27 x64, Maven Wrapper của dự án, Node.js có lệnh node --test, SQL Server cục bộ bật TCP 1433, sqlcmd và Windows Authentication. Đặt thư viện xác thực JDBC x64 khớp phiên bản driver vào .local/native (máy nghiệm thu dùng mssql-jdbc_auth-13.6.2.x64.dll). Chạy PowerShell tại gốc dự án. Không chuyển thư mục .local, bí mật, tệp log, URL đã ký hoặc bản sao dữ liệu sang máy khác.

Dùng CSDL kiểm thử đã được nhóm cấp. Nếu máy mới, nhờ người quản trị cấp database rỗng HTTTBENHVIEN_SPRING_TEST với collation Vietnamese_CI_AS. Chỉ khi database **rỗng** mới chạy hai lệnh sau theo thứ tự. File đầu chứa 26 bảng nền, gồm hai bảng phiếu thuốc. File sau bổ sung hai bảng sổ giao dịch. Không chạy lại file PrescriptionPayments.sql dành cho CSDL khác. Không phục hồi bacpac bệnh viện để demo.

~~~powershell
sqlcmd -S localhost -E -C -d HTTTBENHVIEN_SPRING_TEST -I -b -f 65001 -i docs/sql/EmptyTestSchema.sql
if ($LASTEXITCODE) { throw 'Dừng tạo schema' }
sqlcmd -S localhost -E -C -d HTTTBENHVIEN_SPRING_TEST -I -b -f 65001 -i docs/sql/PaymentTransactions.sql
if ($LASTEXITCODE) { throw 'Dừng tạo sổ giao dịch' }
~~~

Hai script trên không tạo tài khoản hoặc bệnh nhân. Dùng tài khoản thử do nhóm cấp theo vai trò và hồ sơ giả.
Nếu CSDL kiểm thử cũ đã có **24 bảng** và chưa có bảng thanh toán, chạy lệnh sau một lần từ gốc dự án trước khi chạy bộ kiểm thử đầy đủ. Script chỉ thêm bốn bảng còn thiếu vào CSDL kiểm thử. Nếu đã có đủ 28 bảng nghiệp vụ, bỏ qua bước chuẩn bị.

~~~powershell
sqlcmd -S localhost,1433 -E -C -d HTTTBENHVIEN_SPRING_TEST -I -b -f 65001 -i docs/sql/PreparePaymentTests.sql
~~~

## 2. Kiểm tra và đóng gói

Dùng bản làm việc riêng, tránh build đè JAR đang chạy. Kiểm tra tên database trước khi chạy test. Không bật CHECK_VNPAY_HTTP_ACCEPTANCE hoặc kiểm thử kết nối ngoài trong lượt hồi quy thông thường.

~~~powershell
sqlcmd -S localhost -E -C -d HTTTBENHVIEN_SPRING_TEST -b -f 65001 -i docs/sql/ReviewFinanceTest.sql
if ($LASTEXITCODE) { throw 'Kiểm tra lại SQL test' }
$env:SPRING_DATASOURCE_URL='jdbc:sqlserver://localhost:1433;databaseName=HTTTBENHVIEN_SPRING_TEST;integratedSecurity=true;authenticationScheme=NativeAuthentication;encrypt=true;trustServerCertificate=true;loginTimeout=10'
$env:SPRING_JPA_HIBERNATE_DDL_AUTO='none'
$env:SPRING_SQL_INIT_MODE='never'
$env:CHECK_VNPAY_HTTP_ACCEPTANCE='false'
$env:CHECK_VNPAY_SANDBOX='false'
.\mvnw.cmd -B package
if ($LASTEXITCODE) { throw 'Build chưa đạt' }
node --test src/test/js/cashier-payment.test.cjs tools/vnpay-sandbox/gateway.test.cjs tools/vnpay-sandbox/privacy.test.cjs
if ($LASTEXITCODE) { throw 'Test JS chưa đạt' }
~~~

## 3. Chạy nội bộ, không mở tunnel

Lệnh sau chạy ở 18083 để tránh trùng dịch vụ đang nghiệm thu. Dùng cửa sổ PowerShell mới không có khóa thật. Chỉ dùng cho giao diện, tiền mặt trên fixture riêng và xem báo cáo. Không thực hiện VNPay ở cổng này.

~~~powershell
$profileFile=([uri](Resolve-Path tools/vnpay-sandbox/application-vnpay-sandbox.properties).Path).AbsoluteUri
$native=(Resolve-Path .local/native).Path
java --enable-native-access=ALL-UNNAMED "-Djava.library.path=$native" -jar target/htttbenhvien-0.0.1-SNAPSHOT.jar "--spring.config.additional-location=$profileFile" --spring.profiles.active=vnpay-sandbox --server.address=127.0.0.1 --server.port=18083 --VNPAY_TMN_CODE= --VNPAY_HASH_SECRET=
~~~

Mở [đăng nhập nhân viên](http://127.0.0.1:18083/Admin/Account/Login). Dừng riêng tiến trình này bằng Ctrl+C. Nếu lỗi xác thực SQL, kiểm tra đúng DLL, quyền Windows và cổng. Nếu thiếu bảng, dừng và đối chiếu schema. Không đổi sang database bệnh viện.

## 4. Cấu hình VNPay trên máy Sandbox được chỉ định

Cấu hình chung giữ `HOSPITAL_PAYMENT_LEDGER_ENABLED=false` cho các máy chưa có bảng. Profile Sandbox ở mục 3 bật sổ và phiếu thuốc riêng bằng file cấu hình bổ sung. Trước khi bật sổ, kiểm tra đủ hai bảng phiếu thuốc và hai bảng giao dịch. Đối soát các yêu cầu VNPay đang chờ trước khi chuyển chế độ.

Với `HTTTBENHVIEN`, chỉ triển khai `docs/sql/PaymentTransactions.sql` khi được duyệt. Script cần xác nhận tên CSDL bằng `sp_set_session_context` trong cùng phiên kết nối theo chú thích đầu file. Script chỉ tạo hai bảng giao dịch còn thiếu, không tự chạy khi khởi động. Các script tạo dữ liệu kiểm thử chỉ dành cho `HTTTBENHVIEN_SPRING_TEST`.

**Máy đã cấu hình và đang chạy** chỉ kiểm tra dịch vụ nội bộ bằng lệnh dưới, không mở tunnel thứ hai. Không đưa ngrok Authtoken, HASH_SECRET hoặc tệp cấu hình cá nhân lên GitHub.

~~~powershell
node tools/vnpay-sandbox/static-tunnel.cjs Check
~~~

- Backend 127.0.0.1:18081, gateway 127.0.0.1:18082. Cổng công khai chỉ dẫn tới gateway.
- Cổng thanh toán https://sandbox.vnpayment.vn/paymentv2/vpcpay.html
- IPN `https://<miền-ngrok-được-cấp>/vnpay/ipn`
- Return URL http://localhost:18081/Admin/CashierWorkspace/PaymentCallbackVnpay nên phải mở trình duyệt trên chính máy backend.
- Hai cờ hospital.payment-ledger-enabled và hospital.separate-prescription-payments đều phải bật.
- **Máy mới được nhóm chỉ định** cần đặt ngrok.exe bản Windows x64 có chữ ký nhà phát hành trong .local/bin/ngrok-portable. Khi môi trường cũ đã dừng và được nhóm cho phép, dùng lệnh sau đúng một lần. Nhập hostname được cấp, không kèm https hoặc đường dẫn. Dán Authtoken vào ô che ký tự. Script mã hóa bằng Windows DPAPI cho tài khoản hiện tại.

~~~powershell
node tools/vnpay-sandbox/static-tunnel.cjs Configure
~~~

Nếu dùng hộp thoại đồ họa thay cho Configure, đặt VNPAY_NGROK_DOMAIN bằng hostname đã cấp và chạy node tools/vnpay-sandbox/open-static-config.cjs. Không chạy cả hai. Đối chiếu IPN trong trang quản trị Merchant với miền này. Không tự đăng ký Merchant, thay miền hay thay cấu hình đang dùng. Không bật kiểm thử HTTP ngoài khi demo. Bộ thử này yêu cầu VNPAY_NGROK_DOMAIN khớp chính xác với VNPAY_PUBLIC_IPN_URL.

**Khởi động** từ gốc dự án đã build, chỉ khi không có backend, gateway hoặc tunnel trùng cổng.

~~~powershell
node tools/vnpay-sandbox/static-tunnel.cjs Start --payment-credentials
~~~

Nhập TMN_CODE và HASH_SECRET trong hộp thoại che ký tự. Không gửi qua chat hoặc đưa vào lệnh. Máy có hai URL lịch sử có thể đối chiếu lại chữ ký cục bộ. Máy thiếu lịch sử chỉ kiểm tra định dạng. Không sao chép dữ liệu riêng để vượt qua bước này. Cấu hình đã nhập chỉ dùng trong tiến trình. Mã 97 khi thiếu chữ ký chỉ xác nhận endpoint xử lý yêu cầu. Để xác minh IPN thật, đối chiếu mã VNPay, giờ gửi, đích nhận trong lịch sử Merchant với audit IPN và SQL.

## 5. Tích hợp

So sánh với nhánh nhóm trước khi ghép. Giữ nguyên hợp đồng trạng thái của bác sĩ, tiếp đón, xét nghiệm và cấp cứu. Tránh chép đè toàn bộ thư mục. Rà lại thay đổi tại FinancialReportController, PharmacyService, PrintPrescription.html, ba lớp test Java và merchant-dialog.ps1. Chạy lại mục 2 sau khi ghép, kiểm tra từng vai trò và hai loại phiếu in. Không dùng giao dịch đã Paid làm dữ liệu đầu vào cho thao tác thu.
