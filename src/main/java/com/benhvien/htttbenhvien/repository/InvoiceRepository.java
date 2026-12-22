package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.InvoiceRow;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class InvoiceRepository {
    private final JdbcClient db;

    private static final String SELECT = """
            SELECT i.*, p.FullName,
                   CASE WHEN i.Status IN (:paid) THEN 'DaThanhToan'
                        WHEN i.Status IN (:unpaid) THEN 'ChuaThanhToan'
                        ELSE i.Status END displayStatus,
                   CASE WHEN i.Status IN (:paid) THEN FORMAT(i.PaymentDate,'dd/MM/yyyy HH:mm') END date,
                   CASE WHEN i.Status IN (:paid) THEN CONVERT(char(10),i.PaymentDate,103) END shortDate
            FROM dbo.Invoices i LEFT JOIN dbo.Patients p ON p.PatientID=i.PatientID
            """;

    private JdbcClient.StatementSpec select(String clause, Set<String> paid, Set<String> unpaid) {
        return db.sql(SELECT + clause)
                .param("paid", paid)
                .param("unpaid", unpaid);
    }

    public List<InvoiceRow> find(String search, boolean allStatuses, Set<String> matches,
                                 Set<String> paid, Set<String> unpaid) {
        return select("""
                WHERE (:s='' OR CHARINDEX(:s,p.FullName)>0 OR CHARINDEX(:s,CONVERT(varchar(20),i.InvoiceID))>0)
                AND (:allStatuses=1 OR i.Status IN (:statuses)) ORDER BY i.PaymentDate DESC,i.InvoiceID DESC
                """, paid, unpaid).param("s",search).param("allStatuses",allStatuses?1:0)
                .param("statuses",matches).query(InvoiceRow.class).list();
    }

    public List<InvoiceRow> findById(int id, Set<String> paid, Set<String> unpaid) {
        return select(" WHERE i.InvoiceID=:id", paid, unpaid).param("id",id).query(InvoiceRow.class).list();
    }

    public List<InvoiceRow.Line> lines(int id) {
        return db.sql("SELECT *,COALESCE(UnitPrice,0)*COALESCE(Quantity,0) amount FROM dbo.InvoiceDetails WHERE InvoiceID=? ORDER BY InvDetailID")
                 .param(id).query(InvoiceRow.Line.class).list();
    }

    public List<Map<String,Object>> patients() {
        return db.sql("SELECT PatientID,FullName label FROM dbo.Patients ORDER BY FullName").query().listOfRows();
    }

    public List<Map<String,Object>> records() {
        return db.sql("""
                              SELECT r.RecordID,CONCAT(N'BA #',r.RecordID,' - ',p.FullName) label
                              FROM dbo.MedicalRecords r JOIN dbo.Patients p ON r.PatientID=p.PatientID ORDER BY r.RecordID DESC
                              """).query().listOfRows();
    }

    public List<Map<String,Object>> lock(int id) {
        return db.sql("SELECT InvoiceID,Status FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE InvoiceID=?")
                  .param(id).query().listOfRows();
    }

    public Integer transactionCount(int id) {
        return db.sql("SELECT COUNT(*) FROM dbo.PaymentTransactions WHERE InvoiceID=?").param(id).query(Integer.class).single();
    }

    public Integer matchingRecordCount(String record, String patient) {
        return db.sql("SELECT COUNT(*) FROM dbo.MedicalRecords WITH(HOLDLOCK) WHERE RecordID=TRY_CONVERT(int,?) AND PatientID=TRY_CONVERT(int,?)")
              .param(record).param(patient).query(Integer.class).single();
    }

    public List<Integer> lockForRecord(String record) {
        return db.sql("SELECT InvoiceID FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE RecordID=?").param(record).query(Integer.class).list();
    }

    public Integer insert(Map<String,Object> data) {
        return db.sql("""
                    INSERT dbo.Invoices(PatientID,RecordID,BhytAmount,DiscountAmount,TotalAmount,PatientAmount,PaymentMethod,Status,Notes,PaymentDate)
                    OUTPUT inserted.InvoiceID VALUES(:patient,:record,:insurance,:discount,:total,:due,:method,:status,:notes,CASE WHEN :status='DaThanhToan' THEN GETDATE() END)
                    """).params(data).query(Integer.class).single();
    }

    public int update(Map<String,Object> data, int id) {
        return db.sql("""
                   UPDATE dbo.Invoices SET PatientID=:patient,RecordID=:record,BhytAmount=:insurance,DiscountAmount=:discount,TotalAmount=:total,PatientAmount=:due,
                   PaymentMethod=:method,Status=:status,Notes=:notes,
                   PaymentDate=CASE WHEN :status='DaThanhToan' THEN GETDATE() END
                   WHERE InvoiceID=:id
                   """).params(data).param("id",id).update();
    }

    public List<Integer> detailIds(int id) {
        return db.sql("SELECT InvDetailID FROM dbo.InvoiceDetails WHERE InvoiceID=?").param(id).query(Integer.class).list();
    }

    public int insertLine(int id, String type, String name, int qty, BigDecimal price) {
        return db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemName,Quantity,UnitPrice) VALUES(?,?,?,?,?)")
                  .param(id).param(type).param(name).param(qty).param(price).update();
    }

    public int updateLine(String type, String name, int qty, BigDecimal price, int key, int id) {
        return db.sql("UPDATE dbo.InvoiceDetails SET ItemType=?,ItemName=?,Quantity=?,UnitPrice=? WHERE InvDetailID=? AND InvoiceID=?")
                  .param(type).param(name).param(qty).param(price).param(key).param(id).update();
    }

    public int deleteSelectedLines(int id, Set<Integer> previous) {
        return db.sql("DELETE dbo.InvoiceDetails WHERE InvoiceID=:id AND InvDetailID IN (:lines)")
                                   .param("id",id).param("lines",previous).update();
    }

    public int deleteLines(int id) {
        return db.sql("DELETE dbo.InvoiceDetails WHERE InvoiceID=?").param(id).update();
    }

    public int delete(int id) {
        return db.sql("DELETE dbo.Invoices WHERE InvoiceID=?").param(id).update();
    }
}
