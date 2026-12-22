package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.PaymentHistoryRow;
import com.benhvien.htttbenhvien.dto.response.PaymentTransaction;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PaymentLedgerRepository {
    private final JdbcClient db;

    public Integer reviewCount(int invoice, Integer rx) {
        return db.sql("""
            SELECT COUNT(*) FROM dbo.PaymentTransactions WITH(UPDLOCK,HOLDLOCK)
            WHERE Status='Review' AND InvoiceID=:invoice AND
              ((:rx IS NULL AND Kind='Invoice') OR (Kind='Prescription' AND TargetPrescriptionID=:rx))
            """).param("invoice",invoice).param("rx",rx,java.sql.Types.INTEGER).query(Integer.class).single();
    }

    public List<Map<String,Object>> lockInvoice(int id) {
        return db.sql("SELECT InvoiceID,PatientID,Status,COALESCE(TotalAmount,0) total FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE InvoiceID=?")
                .param(id).query().listOfRows();
    }

    public List<Map<String,Object>> lockPrescription(int id) {
        return db.sql("""
            SELECT p.PrescriptionID,p.RecordID,p.Status,r.PatientID FROM dbo.Prescriptions p WITH(UPDLOCK,HOLDLOCK)
            JOIN dbo.MedicalRecords r ON r.RecordID=p.RecordID WHERE p.PrescriptionID=?
            """).param(id).query().listOfRows();
    }

    public List<Map<String,Object>> lockLines(int id) {
        return db.sql("""
            SELECT d.MedicineID,d.Quantity,d.Dosage,m.MedicineName,m.Price,m.StockQuantity,
                   CAST(CASE WHEN m.ExpiryDate<CONVERT(date,GETDATE()) THEN 1 ELSE 0 END AS bit) expired,
                   COALESCE(m.IsActive,1) active
            FROM dbo.PrescriptionDetails d JOIN dbo.Medicines m WITH(UPDLOCK,HOLDLOCK) ON m.MedicineID=d.MedicineID
            WHERE d.PrescriptionID=? ORDER BY d.MedicineID
            """).param(id).query().listOfRows();
    }

    public Long insert(String ref, String kind, int invoice, Integer rx, Integer employee, BigDecimal amount, BigDecimal insurance, BigDecimal discount) {
        return db.sql("""
            INSERT dbo.PaymentTransactions(TxnRef,Kind,InvoiceID,PrescriptionID,TargetPrescriptionID,CollectedBy,Amount,BhytAmount,DiscountAmount)
            OUTPUT inserted.TransactionID VALUES(:ref,:kind,:invoice,:rx,:rx,:employee,:amount,:insurance,:discount)
            """).param("ref",ref).param("kind",kind).param("invoice",invoice).param("rx",rx,java.sql.Types.INTEGER)
                .param("employee",employee,java.sql.Types.INTEGER).param("amount",amount).param("insurance",insurance)
                .param("discount",discount).query(Long.class).single();
    }

    public List<Integer> lockInvoicesForRecord(int record) {
        return db.sql("SELECT InvoiceID FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE RecordID=?")
                .param(record).query(Integer.class).list();
    }

    public int insertLine(long key, Map<String,Object> line) {
        return db.sql("""
            INSERT dbo.PaymentTransactionLines(TransactionID,MedicineID,MedicineName,Quantity,UnitPrice,Dosage) VALUES(?,?,?,?,?,?)
            """).param(key).param(line.get("MedicineID")).param(line.get("MedicineName")).param(line.get("Quantity"))
                .param(line.get("Price")).param(line.get("Dosage")).update();
    }

    public List<Map<String,Object>> snapshot(long id) {
        return db.sql("SELECT MedicineID,MedicineName,Quantity,UnitPrice Price,Dosage FROM dbo.PaymentTransactionLines WHERE TransactionID=? ORDER BY MedicineID")
                .param(id).query().listOfRows();
    }

    public int mark(long id, String state, String code, String provider, String message) {
        return db.sql("""
            UPDATE dbo.PaymentTransactions SET Status=?,CompletedAt=SYSDATETIME(),ResponseCode=?,ProviderTransactionNo=?,Message=?
            WHERE TransactionID=?
            """).param(state).param(code).param(provider)
                .param(message).param(id).update();
    }

    public List<PaymentTransaction> lockTransaction(String reference) {
        return db.sql("SELECT *,CAST(CASE WHEN ExpiresAt<SYSDATETIME() THEN 1 ELSE 0 END AS bit) expired FROM dbo.PaymentTransactions WITH(UPDLOCK,HOLDLOCK) WHERE TxnRef=?")
                .param(reference).query(PaymentTransaction.class).list();
    }

    public Integer duplicateCount(String provider, long key) {
        return db.sql("SELECT COUNT(*) FROM dbo.PaymentTransactions WITH(UPDLOCK,HOLDLOCK) WHERE ProviderTransactionNo=? AND Status='Paid' AND TransactionID<>?")
                .param(provider).param(key).query(Integer.class).single();
    }

    public int settleInvoice(BigDecimal amount, BigDecimal insurance, BigDecimal discount, int invoice) {
        return db.sql("UPDATE dbo.Invoices SET Status='DaThanhToan',PaymentMethod='VNPay',PaymentDate=GETDATE(),PatientAmount=?,BhytAmount=?,DiscountAmount=? WHERE InvoiceID=?")
                    .param(amount).param(insurance).param(discount).param(invoice).update();
    }

    public List<PaymentHistoryRow> history(boolean prescriptions, String search, String status) {
        return db.sql("""
            SELECT TOP(200) t.*,p.FullName,FORMAT(t.CreatedAt,'dd/MM/yyyy HH:mm') created,
                FORMAT(t.CompletedAt,'dd/MM/yyyy HH:mm') completed,
                CASE WHEN t.Status='Pending' AND t.ExpiresAt<SYSDATETIME() THEN N'Chờ kết quả / đã hết hạn' ELSE t.Status END displayStatus
            FROM dbo.PaymentTransactions t JOIN dbo.Invoices i ON i.InvoiceID=t.InvoiceID LEFT JOIN dbo.Patients p ON p.PatientID=i.PatientID
            WHERE (:rx=0 OR t.Kind='Prescription') AND (:status='' OR t.Status=:status)
                AND (:q='' OR CHARINDEX(:q,t.TxnRef)>0 OR CHARINDEX(:q,t.ProviderTransactionNo)>0 OR CHARINDEX(:q,p.FullName)>0)
            ORDER BY t.TransactionID DESC
            """).param("rx",prescriptions?1:0).param("status",status).param("q",search).query(PaymentHistoryRow.class).list();
    }
}
