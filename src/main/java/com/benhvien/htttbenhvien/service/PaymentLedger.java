package com.benhvien.htttbenhvien.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentLedger {
    private final JdbcClient db;
    private final PrescriptionPayments receipts;
    private final boolean enabled;

    public PaymentLedger(JdbcClient db,PrescriptionPayments receipts,
                         @Value("${hospital.payment-ledger-enabled:false}") boolean enabled) {
        this.db=db;this.receipts=receipts;this.enabled=enabled;
    }
    public boolean enabled(){return enabled;}
    private static IllegalArgumentException invalid(String message){return new IllegalArgumentException(message);}
    private static Map<String,String> reply(String code,String message){return Map.of("RspCode",code,"Message",message);}

    @Transactional
    public void requireNoReview(int invoice,Integer rx) {
        if(!enabled) return;
        int count=db.sql("""
            SELECT COUNT(*) FROM dbo.PaymentTransactions WITH(UPDLOCK,HOLDLOCK)
            WHERE Status='Review' AND InvoiceID=:invoice AND
              ((:rx IS NULL AND Kind='Invoice') OR (Kind='Prescription' AND TargetPrescriptionID=:rx))
            """).param("invoice",invoice).param("rx",rx,java.sql.Types.INTEGER).query(Integer.class).single();
        if(count>0) throw invalid("Khoản thu đang cần đối soát VNPay. Không thu lại trước khi xác minh giao dịch.");
    }
    private Map<String,Object> invoice(int id) {
        var rows=db.sql("SELECT InvoiceID,PatientID,Status,COALESCE(TotalAmount,0) total FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE InvoiceID=?")
                .param(id).query().listOfRows();
        if(rows.size()!=1) throw invalid("Không tìm thấy hóa đơn thanh toán.");
        return rows.getFirst();
    }
    private Map<String,Object> prescription(int id) {
        var rows=db.sql("""
            SELECT p.PrescriptionID,p.RecordID,p.Status,r.PatientID FROM dbo.Prescriptions p WITH(UPDLOCK,HOLDLOCK)
            JOIN dbo.MedicalRecords r ON r.RecordID=p.RecordID WHERE p.PrescriptionID=?
            """).param(id).query().listOfRows();
        if(rows.size()!=1) throw invalid("Đơn thuốc không còn tồn tại.");
        return rows.getFirst();
    }
    private List<Map<String,Object>> prescriptionLines(int id) {
        return db.sql("""
            SELECT d.MedicineID,d.Quantity,d.Dosage,m.MedicineName,m.Price,m.StockQuantity,
                   CAST(CASE WHEN m.ExpiryDate<CONVERT(date,GETDATE()) THEN 1 ELSE 0 END AS bit) expired,
                   COALESCE(m.IsActive,1) active
            FROM dbo.PrescriptionDetails d JOIN dbo.Medicines m WITH(UPDLOCK,HOLDLOCK) ON m.MedicineID=d.MedicineID
            WHERE d.PrescriptionID=? ORDER BY d.MedicineID
            """).param(id).query().listOfRows();
    }
    private static BigDecimal total(List<Map<String,Object>> lines) {
        if(lines.isEmpty()) throw invalid("Đơn thuốc chưa có chi tiết.");
        var sum=BigDecimal.ZERO;
        for(var line:lines) {
            int qty=Objects.requireNonNullElse((Integer)line.get("Quantity"),0);
            if(qty<=0 || !(line.get("Price") instanceof BigDecimal price) || price.signum()<0)
                throw invalid("Số lượng hoặc đơn giá thuốc không hợp lệ.");
            if(Boolean.TRUE.equals(line.get("expired"))) throw invalid("Không thể thanh toán thuốc đã hết hạn: "+line.get("MedicineName"));
            if(Boolean.FALSE.equals(line.get("active"))) throw invalid("Thuốc đã ngừng sử dụng.");
            if(qty>Objects.requireNonNullElse((Integer)line.get("StockQuantity"),0)) throw invalid("Không đủ tồn kho: "+line.get("MedicineName"));
            sum=sum.add(price.multiply(BigDecimal.valueOf(qty)));
        }
        return CashierBilling.amountDue(sum,BigDecimal.ZERO,BigDecimal.ZERO);
    }
    private long insert(String ref,String kind,int invoice,Integer rx,Integer employee,BigDecimal amount,BigDecimal insurance,BigDecimal discount) {
        return db.sql("""
            INSERT dbo.PaymentTransactions(TxnRef,Kind,InvoiceID,PrescriptionID,TargetPrescriptionID,CollectedBy,Amount,BhytAmount,DiscountAmount)
            OUTPUT inserted.TransactionID VALUES(:ref,:kind,:invoice,:rx,:rx,:employee,:amount,:insurance,:discount)
            """).param("ref",ref).param("kind",kind).param("invoice",invoice).param("rx",rx,java.sql.Types.INTEGER)
                .param("employee",employee,java.sql.Types.INTEGER).param("amount",amount).param("insurance",insurance)
                .param("discount",discount).query(Long.class).single();
    }
    @Transactional
    public void openInvoice(String ref,int id,BigDecimal amount,BigDecimal insurance,BigDecimal discount) {
        if(!enabled) return;
        var row=invoice(id);
        if(!CashierBilling.collectible(Objects.toString(row.get("Status"),""))) throw invalid("Hóa đơn không còn chờ thanh toán.");
        if(CashierBilling.amountDue((BigDecimal)row.get("total"),insurance,discount).compareTo(amount)!=0)
            throw invalid("Giá trị hóa đơn đã thay đổi, vui lòng tải lại.");
        requireNoReview(id,null);
        insert(ref,"Invoice",id,null,null,amount,insurance,discount);
    }
    public record Order(int invoice,BigDecimal amount){}
    @Transactional
    public Order openPrescription(String ref,int rx,BigDecimal expected,int employee) {
        if(!enabled || !receipts.enabled()) throw invalid("Chưa bật thanh toán điện tử cho thuốc phát sinh.");
        var order=prescription(rx);
        if(!DoctorBilling.PENDING_RX.contains(Objects.toString(order.get("Status"),""))) throw invalid("Đơn thuốc không còn chờ cấp phát.");
        var lines=prescriptionLines(rx);
        var bills=db.sql("SELECT InvoiceID FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE RecordID=?")
                .param(order.get("RecordID")).query(Integer.class).list();
        if(bills.size()!=1) throw invalid("Không xác định được hóa đơn gốc.");
        int id=bills.getFirst();
        var bill=invoice(id);
        if(!DoctorBilling.PAID.contains(Objects.toString(bill.get("Status"),"")) || !Objects.equals(bill.get("PatientID"),order.get("PatientID"))
                || !receipts.pending(rx,id)) throw invalid("Phiếu thuốc không còn chờ thanh toán.");
        requireNoReview(id,rx);
        var amount=total(lines);
        if(expected==null || amount.compareTo(expected)!=0) throw invalid("Số tiền thuốc đã thay đổi. Vui lòng tải lại trước khi thanh toán.");
        long key=insert(ref,"Prescription",id,rx,employee,amount,BigDecimal.ZERO,BigDecimal.ZERO);
        for(var line:lines) db.sql("""
            INSERT dbo.PaymentTransactionLines(TransactionID,MedicineID,MedicineName,Quantity,UnitPrice,Dosage) VALUES(?,?,?,?,?,?)
            """).param(key).param(line.get("MedicineID")).param(line.get("MedicineName")).param(line.get("Quantity"))
                .param(line.get("Price")).param(line.get("Dosage")).update();
        return new Order(id,amount);
    }
    private List<Map<String,Object>> snapshot(long id) {
        return db.sql("SELECT MedicineID,MedicineName,Quantity,UnitPrice Price,Dosage FROM dbo.PaymentTransactionLines WHERE TransactionID=? ORDER BY MedicineID")
                .param(id).query().listOfRows();
    }
    private static boolean matches(List<Map<String,Object>> current,List<Map<String,Object>> saved) {
        if(current.size()!=saved.size()) return false;
        for(int i=0;i<saved.size();i++) {
            var a=current.get(i);var b=saved.get(i);
            if(!Objects.equals(a.get("MedicineID"),b.get("MedicineID")) || !Objects.equals(a.get("Quantity"),b.get("Quantity"))
                    || !Objects.equals(a.get("Dosage"),b.get("Dosage")) || ((BigDecimal)a.get("Price")).compareTo((BigDecimal)b.get("Price"))!=0) return false;
        }
        return true;
    }
    private void mark(long id,String state,Map<String,String> fields,String message) {
        String provider=fields.getOrDefault("vnp_TransactionNo","");
        if(provider.isBlank() || provider.equals("0") || provider.length()>50) provider=null;
        db.sql("""
            UPDATE dbo.PaymentTransactions SET Status=?,CompletedAt=SYSDATETIME(),ResponseCode=?,ProviderTransactionNo=?,Message=?
            WHERE TransactionID=?
            """).param(state).param(fields.getOrDefault("vnp_ResponseCode","")).param(provider)
                .param(message.length()>300?message.substring(0,300):message).param(id).update();
    }
    private Map<String,String> review(long id,Map<String,String> fields,String message) {
        mark(id,"Review",fields,message);
        return reply("04","Cần đối soát: "+message);
    }
    @Transactional
    public Map<String,String> settle(Map<String,String> fields) {
        var rows=db.sql("SELECT *,CAST(CASE WHEN ExpiresAt<SYSDATETIME() THEN 1 ELSE 0 END AS bit) expired FROM dbo.PaymentTransactions WITH(UPDLOCK,HOLDLOCK) WHERE TxnRef=?")
                .param(fields.get("vnp_TxnRef")).query().listOfRows();
        if(rows.isEmpty()) return reply("01","Không tìm thấy yêu cầu thanh toán đã lưu.");
        var tx=rows.getFirst();
        long key=((Number)tx.get("TransactionID")).longValue();
        var amount=(BigDecimal)tx.get("Amount");
        if(!amount.movePointRight(2).toBigIntegerExact().toString().equals(fields.get("vnp_Amount"))) return reply("04","Số tiền không khớp giao dịch đã lưu.");
        String status=(String)tx.get("Status");
        if(status.equals("Paid")) return reply("02","Giao dịch đã được ghi nhận trước đó.");
        if(status.equals("Review")) return reply("04","Giao dịch đang chờ đối soát, không thu lại.");
        boolean success="00".equals(fields.get("vnp_ResponseCode")) && "00".equals(fields.get("vnp_TransactionStatus"));
        if(!success) {
            if(status.equals("Pending")) mark(key,"Failed",fields,"Giao dịch bị hủy hoặc không thành công.");
            return reply("99","Giao dịch bị hủy hoặc không thành công.");
        }
        if(!status.equals("Pending")) return review(key,fields,"Nhận kết quả thành công sau trạng thái thất bại.");
        if(Boolean.TRUE.equals(tx.get("expired"))) {
            try {
                var paid=LocalDateTime.parse(fields.getOrDefault("vnp_PayDate",""),DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
                var created=((java.sql.Timestamp)tx.get("CreatedAt")).toLocalDateTime().withNano(0);
                var expires=((java.sql.Timestamp)tx.get("ExpiresAt")).toLocalDateTime();
                if(paid.isBefore(created) || paid.isAfter(expires)) return review(key,fields,"Thanh toán ngoài thời hạn yêu cầu.");
            } catch(java.time.DateTimeException ex) { return review(key,fields,"Giao dịch hết hạn, cần xác minh thời điểm thanh toán."); }
        }
        String provider=fields.getOrDefault("vnp_TransactionNo","");
        if(provider.isBlank() || provider.equals("0") || provider.length()>50) return review(key,fields,"Thiếu mã giao dịch VNPay hợp lệ.");
        if(db.sql("SELECT COUNT(*) FROM dbo.PaymentTransactions WITH(UPDLOCK,HOLDLOCK) WHERE ProviderTransactionNo=? AND Status='Paid' AND TransactionID<>?")
                .param(provider).param(key).query(Integer.class).single()>0) return review(key,fields,"Mã giao dịch VNPay đã gắn với khoản thu khác.");
        int invoice=(Integer)tx.get("InvoiceID");
        if("Prescription".equals(tx.get("Kind"))) {
            if(tx.get("PrescriptionID")==null) return review(key,fields,"Đơn thuốc đã được hủy.");
            int rx=(Integer)tx.get("PrescriptionID");
            var order=prescription(rx);
            var lines=prescriptionLines(rx);
            var bill=invoice(invoice);
            if(!DoctorBilling.PENDING_RX.contains(Objects.toString(order.get("Status"),"")) ||
                    !DoctorBilling.PAID.contains(Objects.toString(bill.get("Status"),"")) || !Objects.equals(order.get("PatientID"),bill.get("PatientID")))
                return review(key,fields,"Trạng thái hoặc bệnh nhân của đơn thuốc đã thay đổi.");
            if(receipts.collected(rx,invoice)) return review(key,fields,"Phiếu thuốc đã thu bằng giao dịch hoặc phương thức khác.");
            var saved=snapshot(key);
            if(!matches(lines,saved)) return review(key,fields,"Đơn thuốc hoặc giá đã thay đổi sau khi tạo thanh toán.");
            try { if(total(lines).compareTo(amount)!=0) return review(key,fields,"Giá trị thuốc đã thay đổi."); }
            catch(IllegalArgumentException ex) { return review(key,fields,ex.getMessage()); }
            if(!receipts.pending(rx,invoice)) return review(key,fields,"Không còn phiếu thu thuốc phát sinh.");
            receipts.settleVnpay(rx,invoice,(Integer)tx.get("CollectedBy"),amount,saved);
        } else {
            var bill=invoice(invoice);
            if(!CashierBilling.collectible(Objects.toString(bill.get("Status"),""))) return review(key,fields,"Hóa đơn đã thu hoặc không còn cho phép thanh toán.");
            var insurance=(BigDecimal)tx.get("BhytAmount");var discount=(BigDecimal)tx.get("DiscountAmount");
            try { if(CashierBilling.amountDue((BigDecimal)bill.get("total"),insurance,discount).compareTo(amount)!=0) return review(key,fields,"Giá trị hóa đơn đã thay đổi."); }
            catch(IllegalArgumentException ex) { return review(key,fields,ex.getMessage()); }
            db.sql("UPDATE dbo.Invoices SET Status='DaThanhToan',PaymentMethod='VNPay',PaymentDate=GETDATE(),PatientAmount=?,BhytAmount=?,DiscountAmount=? WHERE InvoiceID=?")
                    .param(amount).param(insurance).param(discount).param(invoice).update();
        }
        mark(key,"Paid",fields,"Thanh toán thành công.");
        return reply("00","Thanh toán thành công.");
    }
    public List<Map<String,Object>> history(boolean prescriptions,String search,String status) {
        if(!enabled) return List.of();
        if(!status.isBlank() && !Set.of("Pending","Paid","Failed","Review").contains(status)) throw invalid("Trạng thái giao dịch không hợp lệ.");
        return db.sql("""
            SELECT TOP(200) t.*,p.FullName,FORMAT(t.CreatedAt,'dd/MM/yyyy HH:mm') created,
                FORMAT(t.CompletedAt,'dd/MM/yyyy HH:mm') completed,
                CASE WHEN t.Status='Pending' AND t.ExpiresAt<SYSDATETIME() THEN N'Chờ kết quả / đã hết hạn' ELSE t.Status END displayStatus
            FROM dbo.PaymentTransactions t JOIN dbo.Invoices i ON i.InvoiceID=t.InvoiceID LEFT JOIN dbo.Patients p ON p.PatientID=i.PatientID
            WHERE (:rx=0 OR t.Kind='Prescription') AND (:status='' OR t.Status=:status)
                AND (:q='' OR CHARINDEX(:q,t.TxnRef)>0 OR CHARINDEX(:q,t.ProviderTransactionNo)>0 OR CHARINDEX(:q,p.FullName)>0)
            ORDER BY t.TransactionID DESC
            """).param("rx",prescriptions?1:0).param("status",status).param("q",search).query().listOfRows();
    }
}