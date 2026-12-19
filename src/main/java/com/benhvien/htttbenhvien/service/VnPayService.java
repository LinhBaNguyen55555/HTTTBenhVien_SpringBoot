package com.benhvien.htttbenhvien.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VnPayService {
    private final JdbcClient db;
    private final String merchant,secret,gateway,callback;
    private final PaymentLedger ledger;
    public VnPayService(JdbcClient db,@Value("${VNPAY_TMN_CODE:}") String merchant,@Value("${VNPAY_HASH_SECRET:}") String secret,
                        @Value("${VNPAY_URL:https://sandbox.vnpayment.vn/paymentv2/vpcpay.html}") String gateway,
                        @Value("${VNPAY_RETURN_URL:http://localhost:8081/Admin/CashierWorkspace/PaymentCallbackVnpay}") String callback) {
        this(db,merchant,secret,gateway,callback,new PaymentLedger(db,null,false));
    }

    @org.springframework.beans.factory.annotation.Autowired
    public VnPayService(JdbcClient db,@Value("${VNPAY_TMN_CODE:}") String merchant,@Value("${VNPAY_HASH_SECRET:}") String secret,
                        @Value("${VNPAY_URL:https://sandbox.vnpayment.vn/paymentv2/vpcpay.html}") String gateway,
                        @Value("${VNPAY_RETURN_URL:http://localhost:8081/Admin/CashierWorkspace/PaymentCallbackVnpay}") String callback,
                        PaymentLedger ledger) {
        this.db=db;this.merchant=merchant;this.secret=secret;this.gateway=gateway;this.callback=callback;this.ledger=ledger;
    }

    @Transactional
    public Map<String,Object> doctorQr(int doctor,int invoice,String ip) {
        var rows=db.sql("""
                SELECT i.Status,COALESCE(i.BhytAmount,0) insurance,COALESCE(i.DiscountAmount,0) discount,CASE WHEN COALESCE(i.PatientAmount,0)>0 THEN i.PatientAmount
                ELSE COALESCE(i.TotalAmount,0)-COALESCE(i.BhytAmount,0)-COALESCE(i.DiscountAmount,0) END due
                FROM dbo.Invoices i JOIN dbo.MedicalRecords r ON r.RecordID=i.RecordID WHERE i.InvoiceID=? AND r.DoctorID=?
                """).param(invoice).param(doctor).query().listOfRows();
        if(rows.isEmpty()) throw DoctorVisitService.missing();
        if(!DoctorBilling.UNPAID.contains(Objects.toString(rows.getFirst().get("Status"),""))) return Map.of("success",false,"message","Hóa đơn không ở trạng thái chờ thanh toán.");
        BigDecimal amount=(BigDecimal)rows.getFirst().get("due");
        if(merchant.isBlank() || secret.isBlank()) return Map.of("success",false,"message","Chưa cấu hình tài khoản VNPay của bệnh viện.");
        if(amount==null || amount.signum()<=0) return Map.of("success",false,"message","Hóa đơn không còn số tiền cần thu.");
        if(!validAmount(amount)) return Map.of("success",false,"message","Số tiền VNPay phải là số nguyên từ 1 đến 9.999.999.999 đồng.");
        String ref=reference(invoice);
        String url=paymentUrl(invoice,amount,ip,ref);
        ledger.openInvoice(ref,invoice,amount,(BigDecimal)rows.getFirst().get("insurance"),(BigDecimal)rows.getFirst().get("discount"));
        try {
            var matrix=new QRCodeWriter().encode(url,BarcodeFormat.QR_CODE,370,370);
            var image=new BufferedImage(matrix.getWidth(),matrix.getHeight(),BufferedImage.TYPE_BYTE_BINARY);
            for(int y=0;y<matrix.getHeight();y++) for(int x=0;x<matrix.getWidth();x++) image.setRGB(x,y,matrix.get(x,y)?0:0xffffff);
            var bytes=new ByteArrayOutputStream();
            ImageIO.write(image,"PNG",bytes);
            return Map.of("success",true,"paymentUrl",url,"image","data:image/png;base64,"+Base64.getEncoder().encodeToString(bytes.toByteArray()));
        } catch(Exception ex) {throw new IllegalStateException("Không thể tạo mã QR.",ex);}
    }

    private static String reference(int invoice) {
        return "BV"+invoice+"X"+UUID.randomUUID().toString().replace("-","");
    }

    String cashierUrl(int invoice,BigDecimal amount,BigDecimal insurance,BigDecimal discount,String ip) {
        if (merchant.isBlank() || secret.isBlank()) throw new IllegalArgumentException("Chưa cấu hình tài khoản VNPay của bệnh viện.");
        if (amount==null || amount.signum()<=0) throw new IllegalArgumentException("Hóa đơn không còn số tiền cần thu qua VNPay.");
        String ref=reference(invoice)+"B"+insurance.movePointRight(2).toBigIntegerExact()+"D"+discount.movePointRight(2).toBigIntegerExact();
        String url=paymentUrl(invoice,amount,ip,ref);
        ledger.openInvoice(ref,invoice,amount,insurance,discount);
        return url;
    }

    @Transactional
    public String prescriptionUrl(int rx,BigDecimal expected,int employee,String ip) {
        if(merchant.isBlank() || secret.isBlank()) throw new IllegalArgumentException("Chưa cấu hình tài khoản VNPay của bệnh viện.");
        if(expected==null || !validAmount(expected)) throw new IllegalArgumentException("Số tiền VNPay phải là số nguyên từ 1 đến 9.999.999.999 đồng.");
        String ref="RX"+rx+"X"+UUID.randomUUID().toString().replace("-","");
        var order=ledger.openPrescription(ref,rx,expected,employee);
        return paymentUrl(order.invoice(),order.amount(),ip,ref);
    }

    public boolean prescriptionPaymentsAvailable(){return ledger.enabled() && !merchant.isBlank() && !secret.isBlank();}

    private static boolean validAmount(BigDecimal value) {
        return value.signum()>0 && value.stripTrailingZeros().scale()<=0 && value.compareTo(BigDecimal.TEN.pow(10))<0;
    }

    private String paymentUrl(int invoice,BigDecimal amount,String ip,String reference) {
        if (!validAmount(amount)) throw new IllegalArgumentException("Số tiền VNPay phải là số nguyên từ 1 đến 9.999.999.999 đồng.");
        if ("::1".equals(ip) || "0:0:0:0:0:0:0:1".equals(ip)) ip="127.0.0.1";
        var now=ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        var stamp=DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
        var fields=new TreeMap<String,String>();
        fields.put("vnp_Version","2.1.0"); fields.put("vnp_Command","pay"); fields.put("vnp_TmnCode",merchant);
        fields.put("vnp_Amount",amount.movePointRight(2).toBigIntegerExact().toString()); fields.put("vnp_CurrCode","VND");
        fields.put("vnp_CreateDate",now.format(stamp));fields.put("vnp_ExpireDate",now.plusMinutes(15).format(stamp));fields.put("vnp_IpAddr",ip);
        fields.put("vnp_Locale","vn"); fields.put("vnp_OrderInfo","Thanh toan vien phi hoa don "+invoice);
        fields.put("vnp_OrderType","billpayment");fields.put("vnp_ReturnUrl",callback);
        fields.put("vnp_TxnRef", reference);
        String encoded=encode(fields);
        return gateway+"?"+encoded+"&vnp_SecureHash="+sign(encoded);
    }

    private static String encode(SortedMap<String,String> fields) {
        var query=new StringJoiner("&");
        fields.forEach((key,value)->query.add(URLEncoder.encode(key,StandardCharsets.UTF_8)+"="+URLEncoder.encode(value,StandardCharsets.UTF_8)));
        return query.toString();
    }
    private String sign(String value) {
        try {
            var mac=Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA512"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch(java.security.GeneralSecurityException ex) {throw new IllegalStateException(ex);}
    }

    @Transactional
    public Map<String,String> settle(Map<String,String[]> input) {
        if(secret.isBlank() || merchant.isBlank()) return reply("97","Chưa cấu hình VNPay");
        var fields=new TreeMap<String,String>();
        for(var entry:input.entrySet()) {
            if(!entry.getKey().startsWith("vnp_")) continue;
            if(entry.getValue().length!=1) return reply("97","Dữ liệu chữ ký không hợp lệ");
            if(!entry.getValue()[0].isEmpty()) fields.put(entry.getKey(),entry.getValue()[0]);
        }
        String hash=fields.remove("vnp_SecureHash");fields.remove("vnp_SecureHashType");
        if(hash==null || !hash.matches("(?i)[0-9a-f]{128}") || !MessageDigest.isEqual(HexFormat.of().parseHex(hash),HexFormat.of().parseHex(sign(encode(fields)))) ||
                !merchant.equals(fields.get("vnp_TmnCode"))) return reply("97","Sai chữ ký thanh toán");
        if(ledger.enabled()) return ledger.settle(fields);
        String reference=fields.getOrDefault("vnp_TxnRef","");
        if(!reference.matches("BV[1-9][0-9]{0,9}X[0-9a-f]{32}(B[0-9]{1,18}D[0-9]{1,18})?")) return reply("01","Không tìm thấy giao dịch");
        long id=Long.parseLong(reference.substring(2,reference.indexOf('X')));
        if(id>Integer.MAX_VALUE) return reply("01","Không tìm thấy hóa đơn");
        var rows=db.sql("""
                SELECT Status,Notes,BhytAmount,DiscountAmount,COALESCE(TotalAmount,0) total,CASE WHEN COALESCE(PatientAmount,0)>0 THEN PatientAmount
                ELSE COALESCE(TotalAmount,0)-COALESCE(BhytAmount,0)-COALESCE(DiscountAmount,0) END due
                FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE InvoiceID=?
                """).param((int)id).query().listOfRows();
        if(rows.isEmpty()) return reply("01","Không tìm thấy hóa đơn");
        var row=rows.getFirst();
        BigDecimal insurance=(BigDecimal)row.get("BhytAmount"), discount=(BigDecimal)row.get("DiscountAmount"), due=(BigDecimal)row.get("due");
        int terms=reference.indexOf('B',reference.indexOf('X'));
        if (terms>=0) {
            String[] amounts=reference.substring(terms+1).split("D");
            insurance=new BigDecimal(amounts[0]).movePointLeft(2);
            discount=new BigDecimal(amounts[1]).movePointLeft(2);
            due=((BigDecimal)row.get("total")).subtract(insurance).subtract(discount);
        }
        try {
            CashierBilling.amountDue((BigDecimal)row.get("total"),
                    insurance==null?BigDecimal.ZERO:insurance,discount==null?BigDecimal.ZERO:discount);
        } catch (IllegalArgumentException ex) { return reply("04",ex.getMessage()); }
        if(!validAmount(due) || !due.movePointRight(2).toBigIntegerExact().toString().equals(fields.get("vnp_Amount"))) return reply("04","Số tiền không khớp hóa đơn");
        if(!"00".equals(fields.get("vnp_ResponseCode")) || !"00".equals(fields.get("vnp_TransactionStatus"))) return reply("99","Giao dịch bị hủy hoặc chưa thành công");
        String status=Objects.toString(row.get("Status"),"");
        if(DoctorBilling.PAID.contains(status)) return reply("02","Hóa đơn đã thanh toán");
        if(!CashierBilling.collectible(status)) return reply("01","Trạng thái hóa đơn đã thay đổi");
        String prior=Objects.toString(row.get("Notes"),"");
        String receipt="VNPay TxnRef: "+reference+" | TransactionNo: "+fields.getOrDefault("vnp_TransactionNo","");
        String combined=prior.isEmpty()?receipt:prior+" | "+receipt;
        // Keep existing clinical and billing notes intact if the receipt would exceed nvarchar(500).
        db.sql("UPDATE dbo.Invoices SET Status='DaThanhToan',PaymentMethod='VNPay',PaymentDate=GETDATE(),PatientAmount=?,BhytAmount=?,DiscountAmount=?,Notes=? WHERE InvoiceID=?")
                .param(due).param(insurance).param(discount).param(combined.length()<=500?combined:prior).param((int)id).update();
        return reply("00","Thanh toán thành công");
    }
    private static Map<String,String> reply(String code,String message) {return Map.of("RspCode",code,"Message",message);}
}
