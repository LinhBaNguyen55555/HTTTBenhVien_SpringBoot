package com.benhvien.htttbenhvien.repository;

import java.math.BigDecimal;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class RevenueRepository {
    private final JdbcClient db;

    public static final String PAID = """
             FROM %s i WHERE i.Status IN ('DaThanhToan',N'Đã thanh toán','Paid',N'Hoàn thành','Completed')
             AND i.PaymentDate IS NOT NULL
            """;
    public static final String RECEIVED = "COALESCE(i.PatientAmount,i.TotalAmount,0)";

    // Each receipt contributes its own date and amount, never the previous lab total.
    public String transactions(boolean includeReceipts) {
        if(!includeReceipts) return "dbo.Invoices";
        return """
            (SELECT InvoiceID, PatientID, TotalAmount, PatientAmount, BhytAmount, DiscountAmount,
                    PaymentDate, PaymentMethod, Status FROM dbo.Invoices
             UNION ALL
             SELECT pp.InvoiceID, i.PatientID, pp.TotalAmount, pp.TotalAmount, 0, 0,
                    pp.PaymentDate, pp.PaymentMethod COLLATE DATABASE_DEFAULT, 'DaThanhToan'
             FROM dbo.PrescriptionPayments pp JOIN dbo.Invoices i ON pp.InvoiceID=i.InvoiceID
             WHERE pp.PaymentDate IS NOT NULL)
            """;
    }

    public BigDecimal invoiceDebt(Set<String> states) {
        return db.sql("""
            SELECT COALESCE(SUM(CASE WHEN COALESCE(TotalAmount,0)-COALESCE(BhytAmount,0)-COALESCE(DiscountAmount,0)>0
              THEN COALESCE(TotalAmount,0)-COALESCE(BhytAmount,0)-COALESCE(DiscountAmount,0) ELSE 0 END),0)
            FROM dbo.Invoices WHERE Status IN (:states)
            """).param("states",states).query(BigDecimal.class).single();
    }

    public BigDecimal drugDebt(Set<String> pending, Set<String> paid) {
        return db.sql("""
            SELECT COALESCE(SUM(CONVERT(decimal(18,2),d.Quantity)*m.Price),0)
            FROM dbo.PrescriptionPayments pp JOIN dbo.Prescriptions p ON p.PrescriptionID=pp.PrescriptionID
            JOIN dbo.MedicalRecords r ON r.RecordID=p.RecordID JOIN dbo.Invoices i ON i.InvoiceID=pp.InvoiceID
            JOIN dbo.PrescriptionDetails d ON d.PrescriptionID=p.PrescriptionID JOIN dbo.Medicines m ON m.MedicineID=d.MedicineID
            WHERE pp.PaymentDate IS NULL AND p.Status IN (:pending) AND i.Status IN (:paid) AND i.PatientID=r.PatientID
            """).param("pending",pending).param("paid",paid).query(BigDecimal.class).single();
    }
}
