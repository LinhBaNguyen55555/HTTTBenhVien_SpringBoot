package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.PharmacyBoard;
import com.benhvien.htttbenhvien.dto.response.PharmacyStock;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PharmacyRepository {
    private final JdbcClient db;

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
    private static final String MEDICINES="SELECT MedicineName,ActiveIngredient,Unit,StockQuantity,Price,CONVERT(varchar(10),ExpiryDate,103) expiry, DATEDIFF_BIG(second,GETDATE(),CAST(ExpiryDate AS datetime2))/86400 daysLeft FROM dbo.Medicines WHERE ";

    public List<Map<String,Object>> pending(Set<String> paid) {
        return db.sql("SELECT "+HEADER+" WHERE p.Status IN "+PENDING+" ORDER BY p.CreateDate DESC,p.PrescriptionID DESC").param("paidStatuses", paid).query().listOfRows();
    }

    public List<Map<String,Object>> recent(Set<String> paid) {
        return db.sql("SELECT TOP(20) "+HEADER+" WHERE p.Status IN "+DISPENSED+" ORDER BY p.CreateDate DESC,p.PrescriptionID DESC").param("paidStatuses", paid).query().listOfRows();
    }

    public List<PharmacyBoard.Line> dashboardLines() {
        return db.sql(LINES+" WHERE EXISTS (SELECT 1 FROM dbo.Prescriptions p WHERE p.PrescriptionID=d.PrescriptionID AND p.Status IN "+PENDING+") OR d.PrescriptionID IN (SELECT TOP(20) PrescriptionID FROM dbo.Prescriptions WHERE Status IN "+DISPENSED+" ORDER BY CreateDate DESC, PrescriptionID DESC) ORDER BY d.PrescriptionID,d.MedicineID").query(PharmacyBoard.Line.class).list();
    }

    public Integer medicineCount() {
        return db.sql("SELECT COUNT(*) FROM dbo.Medicines").query(Integer.class).single();
    }

    public List<PharmacyStock> lowStock() {
        return db.sql(MEDICINES+"StockQuantity<=50 ORDER BY MedicineID").query(PharmacyStock.class).list();
    }

    public List<PharmacyStock> expiring() {
        return db.sql(MEDICINES+"ExpiryDate<=DATEADD(day,90,GETDATE()) ORDER BY MedicineID").query(PharmacyStock.class).list();
    }

    public List<PharmacyStock> expired() {
        return db.sql(MEDICINES+"ExpiryDate<CONVERT(date,GETDATE()) ORDER BY MedicineID").query(PharmacyStock.class).list();
    }

    public List<PharmacyStock.Supply> supplies() {
        return db.sql("SELECT SupplyName,Unit,StockQuantity,Supplier FROM dbo.MedicalSupplies WHERE StockQuantity<=20 ORDER BY SupplyID").query(PharmacyStock.Supply.class).list();
    }

    public List<Map<String,Object>> printHeader(int id, Integer doctor, boolean emergency, Set<String> paid) {
        return db.sql("SELECT CASE WHEN p.Status IN "+DISPENSED+" THEN 1 ELSE 0 END dispensed, p.Status rxStatus, "+HEADER+
                " WHERE p.PrescriptionID=:id AND (:doctor IS NULL OR p.DoctorID=:doctor) AND (:emergency=0 OR r.IsEmergency=1)")
                .param("paidStatuses", paid).param("id",id).param("emergency",emergency?1:0).param("doctor",doctor,java.sql.Types.INTEGER).query().listOfRows();
    }

    public List<Map<String,Object>> printLines(int id) {
        return db.sql(LINES+" WHERE d.PrescriptionID=? ORDER BY d.MedicineID").param(id).query().listOfRows();
    }

    public List<Map<String,Object>> lockOrder(int id) {
        return db.sql("SELECT p.RecordID,r.PatientID FROM dbo.Prescriptions p WITH(UPDLOCK,HOLDLOCK) JOIN dbo.MedicalRecords r ON r.RecordID=p.RecordID WHERE p.PrescriptionID=? AND p.Status IN "+PENDING)
                .param(id).query().listOfRows();
    }

    public List<Map<String,Object>> lockLines(int id) {
        return db.sql(LINE_COLUMNS+" WITH(UPDLOCK,HOLDLOCK) ON m.MedicineID=d.MedicineID WHERE d.PrescriptionID=? ORDER BY d.MedicineID")
                .param(id).query().listOfRows();
    }

    public List<Map<String,Object>> lockBills(int id, int patient, int record) {
        return db.sql("""
                SELECT i.InvoiceID,i.Status,i.PatientID,CASE WHEN i.PatientID=:patient AND (%s) THEN 1 ELSE 0 END matches
                FROM dbo.Invoices i WITH(UPDLOCK,HOLDLOCK) JOIN dbo.Prescriptions p ON p.RecordID=i.RecordID
                WHERE p.PrescriptionID=:id AND i.RecordID=:record
                """.formatted(COVERAGE)).param("id",id).param("patient",patient).param("record",record).query().listOfRows();
    }

    public int issueStock(int id) {
        return db.sql("UPDATE m SET StockQuantity=m.StockQuantity-d.Quantity FROM dbo.Medicines m JOIN dbo.PrescriptionDetails d ON d.MedicineID=m.MedicineID WHERE d.PrescriptionID=? AND m.StockQuantity>=d.Quantity")
                .param(id).update();
    }

    public Integer createInvoice(int patient, int record, BigDecimal total, String note) {
        return db.sql("""
                    INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,BhytAmount,DiscountAmount,PatientAmount,Status,PaymentDate,PaymentMethod,Notes)
                    OUTPUT inserted.InvoiceID VALUES(:patient,:record,:total,0,0,:total,'DaThanhToan',GETDATE(),N'Tiền mặt tại nhà thuốc',:note)
                    """).param("patient",patient).param("record",record).param("total",total)
                    .param("note",note).query(Integer.class).single();
    }

    public int addLine(int invoice, Map<String,Object> line) {
        return db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Thuốc',?,?,?,?)")
                    .param(invoice).param(line.get("MedicineID")).param(line.get("MedicineName")).param(line.get("Quantity")).param(line.get("Price")).update();
    }

    public int markInvoicePaid(int invoice) {
        return db.sql("UPDATE dbo.Invoices SET Status='DaThanhToan',PaymentDate=GETDATE(),PaymentMethod=N'Tiền mặt tại nhà thuốc' WHERE InvoiceID=?")
                    .param(invoice).update();
    }

    public int markDispensed(int id) {
        return db.sql("UPDATE dbo.Prescriptions SET Status='DaCapPhat' WHERE PrescriptionID=?").param(id).update();
    }
}
