package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.DispenseRequest;
import com.benhvien.htttbenhvien.dto.response.PharmacyBoard;
import com.benhvien.htttbenhvien.dto.response.PrescriptionPrint;
import com.benhvien.htttbenhvien.repository.PharmacyRepository;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PharmacyService {
    private final PharmacyRepository repository;
    private final PrescriptionPayments payments;
    private final PaymentLedger ledger;
    public PharmacyService(PharmacyRepository repository,PrescriptionPayments payments,PaymentLedger ledger) {this.repository=repository;this.payments=payments;this.ledger=ledger;}

    @Transactional(readOnly=true)
    public PharmacyBoard dashboard() {
        var orders=repository.pending(DoctorBilling.PAID);
        var recent=repository.recent(DoctorBilling.PAID);
        var lines=repository.dashboardLines();
        payments.decorate(orders);
        payments.decorate(recent);
        var linesById = lines.stream().collect(Collectors.groupingBy(PharmacyBoard.Line::PrescriptionID));
        return new PharmacyBoard(orders, recent, linesById, repository.medicineCount(),
                repository.lowStock(), repository.expiring(), repository.expired(), repository.supplies(), ledger.enabled());
    }

    @Transactional(readOnly=true)
    public PrescriptionPrint print(int id,Integer doctor,boolean emergency) {
        var heads=repository.printHeader(id, doctor, emergency, DoctorBilling.PAID);
        if(heads.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        payments.decorate(heads);
        var lines=payments.receiptLines(id);
        if(lines.isEmpty()) lines=repository.printLines(id);
        var total=lines.stream().map(d->(BigDecimal)d.get("lineTotal")).reduce(BigDecimal.ZERO,BigDecimal::add);
        return new PrescriptionPrint(heads.getFirst(), lines, total);
    }

    @Transactional
    public void dispense(DispenseRequest request) {
        int id = request.prescriptionId();
        boolean collect = request.collect();
        Integer employee = request.employeeId();
        BigDecimal expected = request.expectedAmount();
        var orders=repository.lockOrder(id);
        if(orders.isEmpty()) throw new IllegalArgumentException("Không tìm thấy đơn thuốc đang chờ cấp phát.");
        var order=orders.getFirst();
        var lines=repository.lockLines(id);
        if(lines.isEmpty()) throw new IllegalArgumentException("Đơn thuốc chưa có chi tiết cấp phát.");
        var bills=repository.lockBills(id, (int)order.get("PatientID"), (int)order.get("RecordID"));
        var bill=bills.isEmpty()?null:bills.getFirst();
        boolean prepaid=payments.collected(id,bill==null?-1:(int)bill.get("InvoiceID"));
        boolean supplement=prepaid || payments.pending(id,bill==null?-1:(int)bill.get("InvoiceID"));
        if(supplement && (bill==null || !order.get("PatientID").equals(bill.get("PatientID")) ||
                !DoctorBilling.PAID.contains(Objects.toString(bill.get("Status"),"")) || (collect && employee==null)))
            throw PrescriptionPayments.mismatch();
        boolean matches=bill!=null && Integer.valueOf(1).equals(bill.get("matches"));
        if(!supplement && bill!=null && (!matches || bill.get("Status")==null || "Huy".equals(bill.get("Status"))))
            throw new IllegalArgumentException("Vui lòng đối chiếu đơn thuốc và hóa đơn tại quầy thu ngân.");
        boolean paid=prepaid || (!supplement && matches && DoctorBilling.PAID.contains(Objects.toString(bill.get("Status"), "")));
        if(!collect && !paid) throw new IllegalArgumentException("Đơn thuốc này chưa được thanh toán! Vui lòng chọn 'Thu tiền & Cấp phát'.");
        if(collect && paid) throw new IllegalArgumentException("Đơn đã thanh toán. Vui lòng chọn cấp phát nhanh.");
        if(collect && bill!=null) ledger.requireNoReview((int)bill.get("InvoiceID"),supplement?id:null);
        if(prepaid) {
            var saved=payments.receiptLines(id);
            var byMedicine=new HashMap<Object,Map<String,Object>>();
            for(var line:saved) byMedicine.put(line.get("MedicineID"),line);
            if(saved.size()!=lines.size()) throw PrescriptionPayments.mismatch();
            for(var line:lines) {
                var paidLine=byMedicine.get(line.get("MedicineID"));
                if(paidLine==null || !Objects.equals(paidLine.get("Quantity"),line.get("Quantity"))) throw PrescriptionPayments.mismatch();
                line.put("Price",paidLine.get("Price"));
                line.put("lineTotal",paidLine.get("lineTotal"));
            }
        }
        List<String> insufficientItems = new ArrayList<>();
        BigDecimal total=BigDecimal.ZERO;
        for(var line:lines) {
            if (Boolean.TRUE.equals(line.get("expired")))
                throw new IllegalArgumentException("Không thể cấp phát thuốc đã hết hạn: " + line.get("MedicineName") + ".");
            Integer qty=(Integer)line.get("Quantity");
            if(qty==null || qty<=0) throw new IllegalArgumentException("Số lượng kê đơn không hợp lệ.");
            if(!(line.get("Price") instanceof BigDecimal price) || price.signum()<0)
                throw new IllegalArgumentException("Đơn giá thuốc không hợp lệ.");
            int stock = Objects.requireNonNullElse((Integer)line.get("StockQuantity"),0);
            if (qty > stock) {
                insufficientItems.add("%s (Cần: %d, Kho: %d)".formatted(line.get("MedicineName"), qty, stock));
            }
            total=total.add((BigDecimal)line.get("lineTotal"));
        }
        if (!insufficientItems.isEmpty()) {
            throw new IllegalArgumentException("Không đủ tồn kho: " + String.join(", ", insufficientItems));
        }
        if(supplement && collect && (expected==null || total.compareTo(expected)!=0))
            throw new IllegalArgumentException("Số tiền thuốc đã thay đổi. Vui lòng tải lại đơn trước khi thu.");
        int issued=repository.issueStock(id);
        if(issued!=lines.size()) throw new IllegalArgumentException("Tồn kho đã thay đổi. Vui lòng kiểm tra lại đơn.");
        if(supplement && !prepaid) {
            payments.settle(id,(int)bill.get("InvoiceID"),employee,total,lines);
        } else if(collect && bill==null) {
            int invoice=repository.createInvoice((int)order.get("PatientID"), (int)order.get("RecordID"), total,
                    "Thanh toán trực tiếp tại nhà thuốc cho đơn #"+id);
            for(var line:lines) repository.addLine(invoice, line);
        } else if(collect) {
            repository.markInvoicePaid((int)bill.get("InvoiceID"));
        }
        repository.markDispensed(id);
    }
}
