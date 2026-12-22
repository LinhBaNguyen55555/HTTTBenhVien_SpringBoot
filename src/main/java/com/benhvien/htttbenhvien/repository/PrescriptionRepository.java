package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.ClinicalOption;
import com.benhvien.htttbenhvien.dto.response.PrescriptionRow;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PrescriptionRepository {
    private final JdbcClient db;

    private static final String HEADER="""
        SELECT rx.PrescriptionID,rx.RecordID,rx.DoctorID,rx.Status,rx.Note,CONVERT(char(10),rx.CreateDate,103) dateShort,
               FORMAT(rx.CreateDate,'dd/MM/yyyy HH:mm') dateFull,e.FullName DoctorName,p.FullName PatientName
        FROM dbo.Prescriptions rx %s JOIN dbo.MedicalRecords r ON rx.RecordID=r.RecordID
        JOIN dbo.Patients p ON r.PatientID=p.PatientID LEFT JOIN dbo.Employees e ON rx.DoctorID=e.EmpID
        """;
    private static final String LINES="""
        SELECT l.PrescriptionID,l.MedicineID,l.Quantity,l.Dosage,m.MedicineName,m.MedicineCode,m.Unit,m.Price,
               COALESCE(m.Price*l.Quantity,0) amount FROM dbo.PrescriptionDetails l JOIN dbo.Medicines m ON m.MedicineID=l.MedicineID
        """;
    private static final String SCOPE=" (:doctor IS NULL OR rx.DoctorID=:doctor) ";
    private static final String WHERE=" WHERE "+SCOPE+" AND (:q='' OR CHARINDEX(:q,p.FullName)>0 OR CHARINDEX(:q,e.FullName)>0)";

    public List<Map<String,Object>> list(Integer doctor, String search) {
        return db.sql(HEADER.formatted("")+WHERE+" ORDER BY rx.CreateDate DESC,rx.PrescriptionID DESC")
                .param("doctor",doctor).param("q",search).query().listOfRows();
    }

    public List<PrescriptionRow.Preview> previews(Integer doctor, String search) {
        return db.sql(LINES+"""
                JOIN dbo.Prescriptions rx ON rx.PrescriptionID=l.PrescriptionID JOIN dbo.MedicalRecords r ON rx.RecordID=r.RecordID
                JOIN dbo.Patients p ON r.PatientID=p.PatientID LEFT JOIN dbo.Employees e ON rx.DoctorID=e.EmpID
                """+WHERE+" ORDER BY l.PrescriptionID,l.MedicineID").param("doctor",doctor).param("q",search).query(PrescriptionRow.Preview.class).list();
    }

    public List<Map<String,Object>> header(int id, Integer doctor, boolean lock) {
        return db.sql(HEADER.formatted(lock?"WITH(UPDLOCK,HOLDLOCK)":"")+" WHERE rx.PrescriptionID=:id AND "+SCOPE)
                .param("id",id).param("doctor",doctor).query().listOfRows();
    }

    public List<Map<String,Object>> lines(int id) {
        return db.sql(LINES+" WHERE l.PrescriptionID=? ORDER BY l.MedicineID").param(id).query().listOfRows();
    }

    public List<ClinicalOption> records(Integer doctor, Integer id) {
        return db.sql("""
            SELECT r.RecordID id,CONCAT('BA #',r.RecordID,' - ',p.FullName) label FROM dbo.MedicalRecords r
            JOIN dbo.Patients p ON p.PatientID=r.PatientID WHERE :doc IS NULL OR r.DoctorID=:doc OR EXISTS(
            SELECT 1 FROM dbo.Prescriptions rx WHERE rx.PrescriptionID=:id AND rx.RecordID=r.RecordID AND rx.DoctorID=:doc)
            ORDER BY r.RecordID DESC
            """).param("doc",doctor).param("id",id).query(ClinicalOption.class).list();
    }

    public List<ClinicalOption> doctors(Integer doctor) {
        return db.sql("SELECT EmpID id,FullName label FROM dbo.Employees WHERE JobTitle=N'Bác sĩ' AND (:doc IS NULL OR EmpID=:doc) ORDER BY FullName")
                .param("doc",doctor).query(ClinicalOption.class).list();
    }

    public List<Map<String,Object>> medicines(Integer id) {
        return db.sql("""
            SELECT m.MedicineID,m.MedicineName,m.Price,m.StockQuantity,m.Unit FROM dbo.Medicines m
            WHERE COALESCE(m.IsActive,1)=1 OR EXISTS(SELECT 1 FROM dbo.PrescriptionDetails l WHERE l.MedicineID=m.MedicineID AND l.PrescriptionID=?)
            ORDER BY m.MedicineName,m.MedicineID
            """).param(id).query().listOfRows();
    }

    public Integer billed(int id, int record) {
        return db.sql("""
            SELECT COUNT(*) FROM dbo.InvoiceDetails i WITH(UPDLOCK,HOLDLOCK) JOIN dbo.Invoices b ON b.InvoiceID=i.InvoiceID
            JOIN dbo.PrescriptionDetails l ON l.MedicineID=i.ItemID
            WHERE l.PrescriptionID=? AND b.RecordID=? AND i.ItemType=N'Thuốc' AND COALESCE(b.Status,'')<>'Huy'
            """).param(id).param(record).query(Integer.class).single();
    }

    public List<Map<String,Object>> paidInvoices(int record, Set<String> paid) {
        return db.sql("""
                SELECT i.InvoiceID,i.PatientID,r.PatientID ownerId FROM dbo.Invoices i WITH(UPDLOCK,HOLDLOCK)
                JOIN dbo.MedicalRecords r ON r.RecordID=i.RecordID
                WHERE i.RecordID=:record AND i.Status IN (:paid)
                """).param("record",record).param("paid",paid).query().listOfRows();
    }

    public Integer owns(int record, int scope) {
        return db.sql("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE RecordID=? AND DoctorID=?").param(record).param(scope).query(Integer.class).single();
    }

    public Integer validDoctor(int doctor) {
        return db.sql("SELECT COUNT(*) FROM dbo.Employees WHERE EmpID=? AND JobTitle=N'Bác sĩ'")
                .param(doctor).query(Integer.class).single();
    }

    public Integer medicineCount(int medicine, Integer id) {
        return db.sql("""
                SELECT COUNT(*) FROM dbo.Medicines m WHERE m.MedicineID=:medicine AND (COALESCE(m.IsActive,1)=1 OR EXISTS(
                SELECT 1 FROM dbo.PrescriptionDetails l WHERE l.PrescriptionID=:id AND l.MedicineID=m.MedicineID))
                """).param("medicine",medicine).param("id",id).query(Integer.class).single();
    }

    public Integer insert(int record, int doctor, String note, String status) {
        return db.sql("INSERT dbo.Prescriptions(RecordID,DoctorID,Note,Status,CreateDate) OUTPUT inserted.PrescriptionID VALUES(?,?,?,?,GETDATE())")
                .param(record).param(doctor).param(note).param(status).query(Integer.class).single();
    }

    public int update(int record, int doctor, String note, String status, int id) {
        return db.sql("UPDATE dbo.Prescriptions SET RecordID=?,DoctorID=?,Note=?,Status=? WHERE PrescriptionID=?")
                    .param(record).param(doctor).param(note).param(status).param(id).update();
    }

    public int deleteLines(int id) {
        return db.sql("DELETE dbo.PrescriptionDetails WHERE PrescriptionID=?").param(id).update();
    }

    public int insertLine(int id, int medicine, int quantity, String dosage) {
        return db.sql("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity,Dosage) VALUES(?,?,?,?)")
                .param(id).param(medicine).param(quantity).param(dosage).update();
    }

    public int delete(int id) {
        return db.sql("DELETE dbo.Prescriptions WHERE PrescriptionID=?").param(id).update();
    }
}
