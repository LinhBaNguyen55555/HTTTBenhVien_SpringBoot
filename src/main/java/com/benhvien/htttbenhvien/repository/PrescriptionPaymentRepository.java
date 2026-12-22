package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.PrescriptionReceipt;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PrescriptionPaymentRepository {
    private final JdbcClient db;

    public int open(int rx, int invoice) {
        return db.sql("INSERT dbo.PrescriptionPayments(PrescriptionID,InvoiceID) VALUES(?,?)")
                .param(rx).param(invoice).update();
    }

    public List<PrescriptionReceipt.Link> lock(int rx) {
        return db.sql("SELECT InvoiceID,PaymentDate FROM dbo.PrescriptionPayments WITH(UPDLOCK,HOLDLOCK) WHERE PrescriptionID=?")
                .param(rx).query(PrescriptionReceipt.Link.class).list();
    }

    public int cancel(int rx, int invoice) {
        return db.sql("DELETE dbo.PrescriptionPayments WHERE PrescriptionID=? AND InvoiceID=? AND PaymentDate IS NULL")
                .param(rx).param(invoice).update();
    }

    public int settle(String method, int employee, BigDecimal amount, int rx, int invoice) {
        return db.sql("""
            UPDATE dbo.PrescriptionPayments SET PaymentDate=SYSDATETIME(),PaymentMethod=?,
                CollectedBy=?,TotalAmount=? WHERE PrescriptionID=? AND InvoiceID=? AND PaymentDate IS NULL
            """).param(method).param(employee).param(amount).param(rx).param(invoice).update();
    }

    public int insertLine(int rx, Map<String,Object> line) {
        return db.sql("""
                    INSERT dbo.PrescriptionPaymentDetails(PrescriptionID,MedicineID,MedicineName,Quantity,UnitPrice)
                    VALUES(?,?,?,?,?)
                    """).param(rx).param(line.get("MedicineID")).param(line.get("MedicineName"))
                    .param(line.get("Quantity")).param(line.get("Price")).update();
    }

    public List<PrescriptionReceipt> findByPrescriptions(List<Integer> ids) {
        return db.sql("""
                SELECT pp.PrescriptionID,pp.InvoiceID,pp.PaymentDate,pp.TotalAmount
                FROM dbo.PrescriptionPayments pp WHERE pp.PrescriptionID IN (:ids)
                """).param("ids",ids).query(PrescriptionReceipt.class).list();
    }

    public List<Map<String,Object>> receiptLines(int rx) {
        return db.sql("""
            SELECT l.PrescriptionID,l.MedicineID,l.MedicineName,l.Quantity,l.UnitPrice Price,
                   l.Quantity*l.UnitPrice lineTotal,l.Quantity*l.UnitPrice amount,d.Dosage,m.Unit,m.MedicineCode
            FROM dbo.PrescriptionPaymentDetails l
            JOIN dbo.PrescriptionPayments pp ON pp.PrescriptionID=l.PrescriptionID
            JOIN dbo.Medicines m ON m.MedicineID=l.MedicineID
            LEFT JOIN dbo.PrescriptionDetails d ON d.PrescriptionID=l.PrescriptionID AND d.MedicineID=l.MedicineID
            WHERE pp.PaymentDate IS NOT NULL AND l.PrescriptionID=? ORDER BY l.MedicineID
            """).param(rx).query().listOfRows();
    }

    public List<Integer> openPrescriptions(int invoice) {
        return db.sql("SELECT PrescriptionID FROM dbo.PrescriptionPayments WHERE InvoiceID=? AND PaymentDate IS NULL")
                .param(invoice).query(Integer.class).list();
    }

    public Integer linkedCount(int invoice) {
        return db.sql("SELECT COUNT(*) FROM dbo.PrescriptionPayments WITH(UPDLOCK,HOLDLOCK) WHERE InvoiceID=?")
                .param(invoice).query(Integer.class).single();
    }
}
