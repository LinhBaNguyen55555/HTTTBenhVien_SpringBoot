package com.benhvien.htttbenhvien.repository;

import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class VnPayRepository {
    private final JdbcClient db;

    public List<Map<String,Object>> doctorInvoice(int invoice, int doctor) {
        return db.sql("""
                SELECT i.Status,COALESCE(i.BhytAmount,0) insurance,COALESCE(i.DiscountAmount,0) discount,CASE WHEN COALESCE(i.PatientAmount,0)>0 THEN i.PatientAmount
                ELSE COALESCE(i.TotalAmount,0)-COALESCE(i.BhytAmount,0)-COALESCE(i.DiscountAmount,0) END due
                FROM dbo.Invoices i JOIN dbo.MedicalRecords r ON r.RecordID=i.RecordID WHERE i.InvoiceID=? AND r.DoctorID=?
                """).param(invoice).param(doctor).query().listOfRows();
    }

    public List<Map<String,Object>> lockInvoice(int id) {
        return db.sql("""
                SELECT Status,Notes,BhytAmount,DiscountAmount,COALESCE(TotalAmount,0) total,CASE WHEN COALESCE(PatientAmount,0)>0 THEN PatientAmount
                ELSE COALESCE(TotalAmount,0)-COALESCE(BhytAmount,0)-COALESCE(DiscountAmount,0) END due
                FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE InvoiceID=?
                """).param(id).query().listOfRows();
    }

    public int settle(BigDecimal due, BigDecimal insurance, BigDecimal discount, String notes, int id) {
        return db.sql("UPDATE dbo.Invoices SET Status='DaThanhToan',PaymentMethod='VNPay',PaymentDate=GETDATE(),PatientAmount=?,BhytAmount=?,DiscountAmount=?,Notes=? WHERE InvoiceID=?")
                .param(due).param(insurance).param(discount).param(notes).param(id).update();
    }

    public String databaseName() {
        return db.sql("SELECT DB_NAME()").query(String.class).single();
    }
}
