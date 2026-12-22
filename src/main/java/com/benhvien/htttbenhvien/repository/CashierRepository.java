package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.InvoicePrint;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CashierRepository {
    private final JdbcClient db;

    public record Row(int InvoiceID, String Status, String PaymentMethod, String FullName, String Phone,
                      String date, BigDecimal TotalAmount, BigDecimal BhytAmount, BigDecimal DiscountAmount,
                      BigDecimal reduction, BigDecimal PatientAmount, String ItemName, Integer Quantity) {
        @Override public String toString() { return "CashierRow[redacted]"; }
    }

    public List<Row> dashboard(Set<String> open, String emergency, Set<String> paid) {
        return db.sql("""
                SELECT i.InvoiceID, i.Status, i.PaymentMethod, p.FullName, p.Phone,
                       FORMAT(i.PaymentDate,'dd/MM/yyyy HH:mm') date,
                       COALESCE(i.TotalAmount,0) TotalAmount, COALESCE(i.BhytAmount,0) BhytAmount,
                       COALESCE(i.DiscountAmount,0) DiscountAmount,
                       COALESCE(i.BhytAmount,0)+COALESCE(i.DiscountAmount,0) reduction,
                       COALESCE(i.PatientAmount,i.TotalAmount,0) PatientAmount,
                       d.ItemName,d.Quantity
                FROM dbo.Invoices i LEFT JOIN dbo.Patients p ON p.PatientID=i.PatientID
                LEFT JOIN dbo.InvoiceDetails d ON d.InvoiceID=i.InvoiceID
                WHERE i.Status IN (:open) OR i.Status=:emergency OR
                      (i.Status IN (:paid) AND i.PaymentDate>=CONVERT(date,GETDATE())
                       AND i.PaymentDate<DATEADD(day,1,CONVERT(date,GETDATE())))
                ORDER BY i.InvoiceID DESC,d.InvDetailID
                """).param("open",open).param("emergency",emergency)
                    .param("paid",paid).query(Row.class).list();
    }

    public List<Map<String,Object>> lock(int id) {
        return db.sql("SELECT Status,COALESCE(TotalAmount,0) total FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE InvoiceID=?")
                     .param(id).query().listOfRows();
    }

    public int settle(BigDecimal insurance, BigDecimal discount, BigDecimal due, String method, int id) {
        return db.sql("""
               UPDATE dbo.Invoices SET BhytAmount=?,DiscountAmount=?,PatientAmount=?,Status='DaThanhToan',
                   PaymentMethod=?,PaymentDate=GETDATE() WHERE InvoiceID=?
               """).param(insurance).param(discount).param(due).param(method).param(id).update();
    }

    public List<InvoicePrint.Header> printHeader(int key, Integer doctor, int scoped) {
        return db.sql("""
                SELECT i.*,p.FullName,p.Phone,p.BHYT_Code BhytCode,FORMAT(i.PaymentDate,'dd/MM/yyyy HH:mm') date FROM dbo.Invoices i
                LEFT JOIN dbo.Patients p ON p.PatientID=i.PatientID LEFT JOIN dbo.MedicalRecords r ON r.RecordID=i.RecordID
                WHERE i.InvoiceID=:id AND (:scoped=0 OR r.DoctorID=:doctor)
                """).param("id",key).param("doctor",doctor).param("scoped",scoped).query(InvoicePrint.Header.class).list();
    }

    public List<InvoicePrint.Line> printLines(int key) {
        return db.sql("SELECT ItemName,ItemType,Quantity,UnitPrice,Quantity*UnitPrice amount FROM dbo.InvoiceDetails WHERE InvoiceID=? ORDER BY InvDetailID")
                .param(key).query(InvoicePrint.Line.class).list();
    }
}
