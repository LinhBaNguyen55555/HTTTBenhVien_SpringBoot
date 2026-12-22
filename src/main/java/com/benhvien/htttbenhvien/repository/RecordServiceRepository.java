package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.ClinicalOption;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class RecordServiceRepository {
    private final JdbcClient db;

    private static final String SELECT="""
        SELECT rs.RS_ID RsId,rs.RecordID,rs.ServiceID,rs.DoctorID,rs.ResultValue,rs.ResultImages,rs.Status,
               CONVERT(char(10),rs.ExecuteDate,23) ExecuteDate,CONVERT(char(10),rs.ExecuteDate,103) dateShort,
               FORMAT(rs.ExecuteDate,'dd/MM/yyyy HH:mm') dateFull,p.FullName PatientName,s.ServiceName,e.FullName DoctorName
        FROM dbo.RecordServices rs %s JOIN dbo.MedicalRecords r ON r.RecordID=rs.RecordID
        JOIN dbo.Patients p ON p.PatientID=r.PatientID JOIN dbo.MedicalServices s ON s.ServiceID=rs.ServiceID
        LEFT JOIN dbo.Employees e ON e.EmpID=rs.DoctorID
        """;
    private static final String SCOPE="(:doctor IS NULL OR rs.DoctorID=:doctor)";
    public List<Map<String,Object>> search(Integer scope, String search) {
        return db.sql(SELECT.formatted("")+" WHERE "+SCOPE+"""
             AND (:q='' OR CHARINDEX(:q,p.FullName)>0 OR CHARINDEX(:q,s.ServiceName)>0 OR CHARINDEX(:q,e.FullName)>0)
             ORDER BY rs.ExecuteDate DESC,rs.RS_ID DESC
            """).param("doctor",scope).param("q",search).query().listOfRows();
    }

    public List<Map<String,Object>> find(Integer scope, int id, boolean lock) {
        return db.sql(SELECT.formatted(lock?"WITH(UPDLOCK,HOLDLOCK)":"")+" WHERE rs.RS_ID=:id AND "+SCOPE)
                .param("doctor",scope).param("id",id).query().listOfRows();
    }

    public List<ClinicalOption> records(Integer scope) {
        return db.sql("""
            SELECT r.RecordID id,CONCAT('BA #',r.RecordID,' - ',p.FullName) label FROM dbo.MedicalRecords r
            JOIN dbo.Patients p ON p.PatientID=r.PatientID WHERE :doc IS NULL OR r.DoctorID=:doc
            OR EXISTS(SELECT 1 FROM dbo.RecordServices rs WHERE rs.RecordID=r.RecordID AND rs.DoctorID=:doc)
            ORDER BY r.RecordID DESC
            """).param("doc",scope).query(ClinicalOption.class).list();
    }

    public List<ClinicalOption> doctors(Integer scope) {
        return db.sql("SELECT EmpID id,FullName label FROM dbo.Employees WHERE JobTitle=N'Bác sĩ' AND (:doc IS NULL OR EmpID=:doc) ORDER BY FullName")
                .param("doc",scope).query(ClinicalOption.class).list();
    }

    public List<ClinicalOption> services() {
        return db.sql("SELECT ServiceID id,ServiceName label FROM dbo.MedicalServices ORDER BY ServiceName").query(ClinicalOption.class).list();
    }

    public Integer billed(int record, int service) {
        return db.sql("""
                SELECT COUNT(*) FROM dbo.InvoiceDetails d WITH(UPDLOCK,HOLDLOCK) JOIN dbo.Invoices i ON d.InvoiceID=i.InvoiceID
                WHERE i.RecordID=? AND d.ItemType=N'Dịch vụ' AND d.ItemID=? AND COALESCE(i.Status,'')<>'Huy'
                """).param(record).param(service).query(Integer.class).single();
    }

    public Integer owns(int record, int scope) {
        return db.sql("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE RecordID=? AND DoctorID=?").param(record).param(scope).query(Integer.class).single();
    }

    public Integer doctorCount(int doctor) {
        return db.sql("SELECT COUNT(*) FROM dbo.Employees WHERE EmpID=? AND JobTitle=N'Bác sĩ'").param(doctor).query(Integer.class).single();
    }

    public Integer canChange(int record, int service) {
        return db.sql("""
                SELECT COUNT(*) FROM dbo.MedicalRecords r WHERE r.RecordID=:record AND (r.IsEmergency=1 OR EXISTS(
                    SELECT 1 FROM dbo.Invoices i JOIN dbo.InvoiceDetails d ON d.InvoiceID=i.InvoiceID
                    WHERE i.RecordID=r.RecordID AND d.ItemType=N'Dịch vụ' AND d.ItemID=:service
                    AND i.Status IN ('DaThanhToan',N'Đã thanh toán','Paid','Completed',N'Hoàn thành')))
                """).param("record",record).param("service",service).query(Integer.class).single();
    }

    public int delete(int id) {
        return db.sql("DELETE dbo.RecordServices WHERE RS_ID=?").param(id).update();
    }

    public void save(Integer id, int record, int service, int doctor, String result, String img, String status, LocalDate date) {
        String sql=id==null?"""
            INSERT dbo.RecordServices(RecordID,ServiceID,DoctorID,ResultValue,ResultImages,Status,ExecuteDate)
            VALUES(:record,:service,:doctor,:result,:img,:status,COALESCE(:date,GETDATE()))
            """:"""
            UPDATE dbo.RecordServices SET RecordID=:record,ServiceID=:service,DoctorID=:doctor,ResultValue=:result,ResultImages=:img,
                Status=:status,ExecuteDate=CASE WHEN CAST(ExecuteDate AS date)=:date THEN ExecuteDate ELSE :date END WHERE RS_ID=:id
            """;
        var cmd=db.sql(sql).param("record",record).param("service",service).param("doctor",doctor)
                .param("result",result).param("img",img).param("status",status).param("date",date);
        if(id!=null)cmd=cmd.param("id",id);
        cmd.update();
    }
}
