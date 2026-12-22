package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.PaymentHistoryQuery;
import com.benhvien.htttbenhvien.dto.request.VnPayNotification;
import com.benhvien.htttbenhvien.dto.response.PaymentHistoryRow;
import com.benhvien.htttbenhvien.dto.response.PaymentOrder;
import com.benhvien.htttbenhvien.repository.PaymentLedgerRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentLedger {
    private final PaymentLedgerRepository repository;
    private final PrescriptionPayments receipts;
    private final boolean enabled;

    public PaymentLedger(PaymentLedgerRepository repository,PrescriptionPayments receipts,
                         @Value("${hospital.payment-ledger-enabled:false}") boolean enabled) {
        this.repository=repository;this.receipts=receipts;this.enabled=enabled;
    }
    public boolean enabled(){return enabled;}
    private static IllegalArgumentException invalid(String message){return new IllegalArgumentException(message);}
    private static Map<String,String> reply(String code,String message){return Map.of("RspCode",code,"Message",message);}

    @Transactional
    public void requireNoReview(int invoice,Integer rx) {
        if(!enabled) return;
        int count=repository.reviewCount(invoice, rx);
        if(count>0) throw invalid("Khoản thu đang cần đối soát VNPay. Không thu lại trước khi xác minh giao dịch.");
    }
    private Map<String,Object> invoice(int id) {
        var rows=repository.lockInvoice(id);
        if(rows.size()!=1) throw invalid("Không tìm thấy hóa đơn thanh toán.");
        return rows.getFirst();
    }
    private Map<String,Object> prescription(int id) {
        var rows=repository.lockPrescription(id);
        if(rows.size()!=1) throw invalid("Đơn thuốc không còn tồn tại.");
        return rows.getFirst();
    }
    private List<Map<String,Object>> prescriptionLines(int id) {
        return repository.lockLines(id);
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
    @Transactional
    public void openInvoice(String ref,int id,BigDecimal amount,BigDecimal insurance,BigDecimal discount) {
        if(!enabled) return;
        var row=invoice(id);
        if(!CashierBilling.collectible(Objects.toString(row.get("Status"),""))) throw invalid("Hóa đơn không còn chờ thanh toán.");
        if(CashierBilling.amountDue((BigDecimal)row.get("total"),insurance,discount).compareTo(amount)!=0)
            throw invalid("Giá trị hóa đơn đã thay đổi, vui lòng tải lại.");
        requireNoReview(id,null);
        repository.insert(ref,"Invoice",id,null,null,amount,insurance,discount);
    }
    @Transactional
    public PaymentOrder openPrescription(String ref,int rx,BigDecimal expected,int employee) {
        if(!enabled || !receipts.enabled()) throw invalid("Chưa bật thanh toán điện tử cho thuốc phát sinh.");
        var order=prescription(rx);
        if(!DoctorBilling.PENDING_RX.contains(Objects.toString(order.get("Status"),""))) throw invalid("Đơn thuốc không còn chờ cấp phát.");
        var lines=prescriptionLines(rx);
        var bills=repository.lockInvoicesForRecord((int)order.get("RecordID"));
        if(bills.size()!=1) throw invalid("Không xác định được hóa đơn gốc.");
        int id=bills.getFirst();
        var bill=invoice(id);
        if(!DoctorBilling.PAID.contains(Objects.toString(bill.get("Status"),"")) || !Objects.equals(bill.get("PatientID"),order.get("PatientID"))
                || !receipts.pending(rx,id)) throw invalid("Phiếu thuốc không còn chờ thanh toán.");
        requireNoReview(id,rx);
        var amount=total(lines);
        if(expected==null || amount.compareTo(expected)!=0) throw invalid("Số tiền thuốc đã thay đổi. Vui lòng tải lại trước khi thanh toán.");
        long key=repository.insert(ref,"Prescription",id,rx,employee,amount,BigDecimal.ZERO,BigDecimal.ZERO);
        for(var line:lines) repository.insertLine(key, line);
        return new PaymentOrder(id,amount);
    }
    private List<Map<String,Object>> snapshot(long id) {
        return repository.snapshot(id);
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
    private void mark(long id,String state,VnPayNotification fields,String message) {
        String provider=fields.providerNumber();
        if(provider.isBlank() || provider.equals("0") || provider.length()>50) provider=null;
        repository.mark(id, state, fields.responseCode(), provider,
                message.length() > 300 ? message.substring(0,300) : message);
    }
    private Map<String,String> review(long id,VnPayNotification fields,String message) {
        mark(id,"Review",fields,message);
        return reply("04","Cần đối soát: "+message);
    }
    @Transactional
    public Map<String,String> settle(VnPayNotification fields) {
        var rows=repository.lockTransaction(fields.reference());
        if(rows.isEmpty()) return reply("01","Không tìm thấy yêu cầu thanh toán đã lưu.");
        var tx=rows.getFirst();
        long key=tx.TransactionID();
        var amount=tx.Amount();
        if(!amount.movePointRight(2).toBigIntegerExact().toString().equals(fields.amount())) return reply("04","Số tiền không khớp giao dịch đã lưu.");
        String status=tx.Status();
        if(status.equals("Paid")) return reply("02","Giao dịch đã được ghi nhận trước đó.");
        if(status.equals("Review")) return reply("04","Giao dịch đang chờ đối soát, không thu lại.");
        boolean success="00".equals(fields.responseCode()) && "00".equals(fields.status());
        if(!success) {
            if(status.equals("Pending")) mark(key,"Failed",fields,"Giao dịch bị hủy hoặc không thành công.");
            return reply("99","Giao dịch bị hủy hoặc không thành công.");
        }
        if(!status.equals("Pending")) return review(key,fields,"Nhận kết quả thành công sau trạng thái thất bại.");
        if(tx.expired()) {
            try {
                var paid=LocalDateTime.parse(fields.payDate(),DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
                var created=tx.CreatedAt().toLocalDateTime().withNano(0);
                var expires=tx.ExpiresAt().toLocalDateTime();
                if(paid.isBefore(created) || paid.isAfter(expires)) return review(key,fields,"Thanh toán ngoài thời hạn yêu cầu.");
            } catch(java.time.DateTimeException ex) { return review(key,fields,"Giao dịch hết hạn, cần xác minh thời điểm thanh toán."); }
        }
        String provider=fields.providerNumber();
        if(provider.isBlank() || provider.equals("0") || provider.length()>50) return review(key,fields,"Thiếu mã giao dịch VNPay hợp lệ.");
        if(repository.duplicateCount(provider, key)>0) return review(key,fields,"Mã giao dịch VNPay đã gắn với khoản thu khác.");
        int invoice=tx.InvoiceID();
        if("Prescription".equals(tx.Kind())) {
            if(tx.PrescriptionID()==null) return review(key,fields,"Đơn thuốc đã được hủy.");
            int rx=tx.PrescriptionID();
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
            receipts.settleVnpay(rx,invoice,tx.CollectedBy(),amount,saved);
        } else {
            var bill=invoice(invoice);
            if(!CashierBilling.collectible(Objects.toString(bill.get("Status"),""))) return review(key,fields,"Hóa đơn đã thu hoặc không còn cho phép thanh toán.");
            var insurance=tx.BhytAmount();var discount=tx.DiscountAmount();
            try { if(CashierBilling.amountDue((BigDecimal)bill.get("total"),insurance,discount).compareTo(amount)!=0) return review(key,fields,"Giá trị hóa đơn đã thay đổi."); }
            catch(IllegalArgumentException ex) { return review(key,fields,ex.getMessage()); }
            repository.settleInvoice(amount, insurance, discount, invoice);
        }
        mark(key,"Paid",fields,"Thanh toán thành công.");
        return reply("00","Thanh toán thành công.");
    }
    public List<PaymentHistoryRow> history(PaymentHistoryQuery query) {
        String status = query.status();
        if(!enabled) return List.of();
        if(!status.isBlank() && !Set.of("Pending","Paid","Failed","Review").contains(status)) throw invalid("Trạng thái giao dịch không hợp lệ.");
        return repository.history(query.prescriptions(), query.search(), status);
    }
}
