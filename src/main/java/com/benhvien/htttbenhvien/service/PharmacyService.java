package com.benhvien.htttbenhvien.service;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PharmacyService {
    private static final String PENDING="('ChoCapPhat',N'Chờ cấp phát','Pending',N'Mới','New')";
    private static final String DISPENSED="('DaCapPhat',N'Đã cấp phát','Dispensed','Completed',N'Hoàn thành')";
    // A billed quantity can cover only one issue. Allocate it in prescription order.
    private static final String COVERAGE="""
            EXISTS (SELECT 1 FROM dbo.PrescriptionDetails WHERE PrescriptionID=p.PrescriptionID)
            AND NOT EXISTS (
                SELECT 1 FROM dbo.PrescriptionDetails d
                WHERE d.PrescriptionID=p.PrescriptionID AND (ISNULL(d.Quantity,0)<=0 OR
                    COALESCE((SELECT SUM(CONVERT(bigint,l.Quantity)) FROM dbo.InvoiceDetails l
                              WHERE l.InvoiceID=i.InvoiceID AND l.ItemType=N'Thuốc' AND l.ItemID=d.MedicineID),0)
                    < (SELECT SUM(CONVERT(bigint,x.Quantity)) FROM dbo.PrescriptionDetails x
                       JOIN dbo.Prescriptions prev ON prev.PrescriptionID=x.PrescriptionID
                       WHERE prev.RecordID=p.RecordID AND prev.PrescriptionID<=p.PrescriptionID
                       AND x.MedicineID=d.MedicineID AND (prev.Status IN %s OR prev.Status IN %s))))
            """.formatted(PENDING,DISPENSED);
    private static final String HEADER="""
            p.PrescriptionID id,p.RecordID,r.PatientID,i.InvoiceID,i.PatientID invoicePatient,i.Status invoiceStatus,b.FullName patient,b.PatientCode,b.Phone,e.FullName doctor,p.Note,
            FORMAT(p.CreateDate,'dd/MM/yyyy HH:mm') date,
            CASE WHEN i.InvoiceID IS NOT NULL AND (i.PatientID IS NULL OR i.PatientID<>r.PatientID OR i.Status IS NULL OR i.Status='Huy'
                 OR NOT (%s)) THEN -1 WHEN i.Status IN (:paidStatuses) THEN 1 ELSE 0 END paid,
            COALESCE(CASE WHEN i.Status<>'Huy' AND i.Status NOT IN (:paidStatuses) THEN COALESCE(i.PatientAmount,0) END,
                 (SELECT SUM(d.Quantity*m.Price) FROM dbo.PrescriptionDetails d JOIN dbo.Medicines m ON m.MedicineID=d.MedicineID WHERE d.PrescriptionID=p.PrescriptionID),0) amount
            FROM dbo.Prescriptions p JOIN dbo.MedicalRecords r ON r.RecordID=p.RecordID JOIN dbo.Patients b ON b.PatientID=r.PatientID
            LEFT JOIN dbo.Employees e ON e.EmpID=p.DoctorID LEFT JOIN dbo.Invoices i ON i.RecordID=r.RecordID
            """.formatted(COVERAGE);
    private static final String LINE_COLUMNS="""
            SELECT d.PrescriptionID,d.MedicineID,d.Quantity,d.Dosage,m.MedicineName,m.Price,m.Unit,m.StockQuantity,
                   CAST(CASE WHEN m.ExpiryDate<CONVERT(date,GETDATE()) THEN 1 ELSE 0 END AS bit) expired,
                   COALESCE(d.Quantity,0)*m.Price lineTotal FROM dbo.PrescriptionDetails d JOIN dbo.Medicines m
            """;
    private static final String LINES=LINE_COLUMNS+" ON m.MedicineID=d.MedicineID ";
    private final JdbcClient db;
    private final PrescriptionPayments payments;
    private final PaymentLedger ledger;
    public PharmacyService(JdbcClient db,PrescriptionPayments payments) {this(db,payments,new PaymentLedger(db,payments,false));}
    @org.springframework.beans.factory.annotation.Autowired
    public PharmacyService(JdbcClient db,PrescriptionPayments payments,PaymentLedger ledger) {this.db=db;this.payments=payments;this.ledger=ledger;}

    @Transactional(readOnly=true)
    public Map<String,Object> dashboard() {
        var model=new HashMap<String,Object>();
        var orders=db.sql("SELECT "+HEADER+" WHERE p.Status IN "+PENDING+" ORDER BY p.CreateDate DESC,p.PrescriptionID DESC").param("paidStatuses", DoctorBilling.PAID).query().listOfRows();
        var recent=db.sql("SELECT TOP(20) "+HEADER+" WHERE p.Status IN "+DISPENSED+" ORDER BY p.CreateDate DESC,p.PrescriptionID DESC").param("paidStatuses", DoctorBilling.PAID).query().listOfRows();
        var lines=db.sql(LINES+" WHERE EXISTS (SELECT 1 FROM dbo.Prescriptions p WHERE p.PrescriptionID=d.PrescriptionID AND p.Status IN "+PENDING+") OR d.PrescriptionID IN (SELECT TOP(20) PrescriptionID FROM dbo.Prescriptions WHERE Status IN "+DISPENSED+" ORDER BY CreateDate DESC, PrescriptionID DESC) ORDER BY d.PrescriptionID,d.MedicineID").query().listOfRows();
        payments.decorate(orders);
        payments.decorate(recent);
        model.put("pendingPrescriptions",orders);
        model.put("dispensedToday",recent);
        model.put("linesById",lines.stream().collect(Collectors.groupingBy(row->row.get("PrescriptionID"))));
        model.put("pendingCount",orders.size());
        model.put("totalMedicines",db.sql("SELECT COUNT(*) FROM dbo.Medicines").query(Integer.class).single());
        String meds="SELECT MedicineName,ActiveIngredient,Unit,StockQuantity,Price,CONVERT(varchar(10),ExpiryDate,103) expiry, DATEDIFF_BIG(second,GETDATE(),CAST(ExpiryDate AS datetime2))/86400 daysLeft FROM dbo.Medicines WHERE ";
        var low=db.sql(meds+"StockQuantity<=50 ORDER BY MedicineID").query().listOfRows();
        var expiring=db.sql(meds+"ExpiryDate<=DATEADD(day,90,GETDATE()) ORDER BY MedicineID").query().listOfRows();
        var expired=db.sql(meds+"ExpiryDate<CONVERT(date,GETDATE()) ORDER BY MedicineID").query().listOfRows();
        var supplies=db.sql("SELECT SupplyName,Unit,StockQuantity,Supplier FROM dbo.MedicalSupplies WHERE StockQuantity<=20 ORDER BY SupplyID").query().listOfRows();
        model.put("lowStockMedicines",low); model.put("lowStockCount",low.size());
        model.put("expiringMedicines",expiring); model.put("expiringCount",expiring.size());
        model.put("expiredMedicines",expired); model.put("expiredCount",expired.size());
        model.put("lowStockSupplies",supplies); model.put("lowStockSupplyCount",supplies.size());
        model.put("totalAlerts",low.size()+expiring.size()+expired.size());
        model.put("paymentLedgerEnabled", ledger.enabled());
        return model;
    }

    @Transactional(readOnly=true)
    public Map<String,Object> print(int id,Integer doctor,boolean emergency) {
        var heads=db.sql("SELECT CASE WHEN p.Status IN "+DISPENSED+" THEN 1 ELSE 0 END dispensed, p.Status rxStatus, "+HEADER+
                " WHERE p.PrescriptionID=:id AND (:doctor IS NULL OR p.DoctorID=:doctor) AND (:emergency=0 OR r.IsEmergency=1)")
                .param("paidStatuses", DoctorBilling.PAID).param("id",id).param("emergency",emergency?1:0).param("doctor",doctor,java.sql.Types.INTEGER).query().listOfRows();
        if(heads.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        payments.decorate(heads);
        var lines=payments.receiptLines(id);
        if(lines.isEmpty()) lines=db.sql(LINES+" WHERE d.PrescriptionID=? ORDER BY d.MedicineID").param(id).query().listOfRows();
        var total=lines.stream().map(d->(BigDecimal)d.get("lineTotal")).reduce(BigDecimal.ZERO,BigDecimal::add);
        return Map.of("order",heads.getFirst(),"lines",lines,"total",total);
    }

    @Transactional
    public void dispense(int id,boolean collect,Integer employee,BigDecimal expected) {
        var orders=db.sql("SELECT p.RecordID,r.PatientID FROM dbo.Prescriptions p WITH(UPDLOCK,HOLDLOCK) JOIN dbo.MedicalRecords r ON r.RecordID=p.RecordID WHERE p.PrescriptionID=? AND p.Status IN "+PENDING)
                .param(id).query().listOfRows();
        if(orders.isEmpty()) throw new IllegalArgumentException("Không tìm thấy đơn thuốc đang chờ cấp phát.");
        var order=orders.getFirst();
        var lines=db.sql(LINE_COLUMNS+" WITH(UPDLOCK,HOLDLOCK) ON m.MedicineID=d.MedicineID WHERE d.PrescriptionID=? ORDER BY d.MedicineID")
                .param(id).query().listOfRows();
        if(lines.isEmpty()) throw new IllegalArgumentException("Đơn thuốc chưa có chi tiết cấp phát.");
        var bills=db.sql("""
                SELECT i.InvoiceID,i.Status,i.PatientID,CASE WHEN i.PatientID=:patient AND (%s) THEN 1 ELSE 0 END matches
                FROM dbo.Invoices i WITH(UPDLOCK,HOLDLOCK) JOIN dbo.Prescriptions p ON p.RecordID=i.RecordID
                WHERE p.PrescriptionID=:id AND i.RecordID=:record
                """.formatted(COVERAGE)).param("id",id).param("patient",order.get("PatientID")).param("record",order.get("RecordID")).query().listOfRows();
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
        int issued=db.sql("UPDATE m SET StockQuantity=m.StockQuantity-d.Quantity FROM dbo.Medicines m JOIN dbo.PrescriptionDetails d ON d.MedicineID=m.MedicineID WHERE d.PrescriptionID=? AND m.StockQuantity>=d.Quantity")
                .param(id).update();
        if(issued!=lines.size()) throw new IllegalArgumentException("Tồn kho đã thay đổi. Vui lòng kiểm tra lại đơn.");
        if(supplement && !prepaid) {
            payments.settle(id,(int)bill.get("InvoiceID"),employee,total,lines);
        } else if(collect && bill==null) {
            int invoice=db.sql("""
                    INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,BhytAmount,DiscountAmount,PatientAmount,Status,PaymentDate,PaymentMethod,Notes)
                    OUTPUT inserted.InvoiceID VALUES(:patient,:record,:total,0,0,:total,'DaThanhToan',GETDATE(),N'Tiền mặt tại nhà thuốc',:note)
                    """).param("patient",order.get("PatientID")).param("record",order.get("RecordID")).param("total",total)
                    .param("note","Thanh toán trực tiếp tại nhà thuốc cho đơn #"+id).query(Integer.class).single();
            for(var line:lines) db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Thuốc',?,?,?,?)")
                    .param(invoice).param(line.get("MedicineID")).param(line.get("MedicineName")).param(line.get("Quantity")).param(line.get("Price")).update();
        } else if(collect) {
            db.sql("UPDATE dbo.Invoices SET Status='DaThanhToan',PaymentDate=GETDATE(),PaymentMethod=N'Tiền mặt tại nhà thuốc' WHERE InvoiceID=?")
                    .param(bill.get("InvoiceID")).update();
        }
        db.sql("UPDATE dbo.Prescriptions SET Status='DaCapPhat' WHERE PrescriptionID=?").param(id).update();
    }
}
