package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.ClinicalOption;
import com.benhvien.htttbenhvien.dto.response.MedicalRecordRow;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class MedicalRecordRepository {
    private final JdbcClient db;

    private static final String SELECT = """
        SELECT r.RecordID RecordId,r.PatientID PatientId,r.DoctorID DoctorId,r.AppointmentID AppointmentId,
               r.ICD_Code IcdCode,r.RecordType,r.Symptoms,r.Diagnosis,r.Conclusion,r.Notes,r.BloodPressure,
               r.PulseRate,r.Temperature,r.Height,r.Weight,r.SpO2,p.FullName patientName,p.Gender,
               e.FullName doctorName,i.DiseaseName,CONVERT(char(10),r.VisitDate,23) VisitDate,
               CONVERT(char(10),r.VisitDate,103) date
        FROM dbo.MedicalRecords r JOIN dbo.Patients p ON p.PatientID=r.PatientID
        JOIN dbo.Employees e ON e.EmpID=r.DoctorID LEFT JOIN dbo.ICD_Dictionary i ON i.ICD_Code=r.ICD_Code
        """;

    public List<MedicalRecordRow> find(String search, int scope) {
        return db.sql(SELECT+"""
            WHERE (:doctor=0 OR r.DoctorID=:doctor) AND (:q='' OR CHARINDEX(:q,p.FullName)>0 OR
                  CHARINDEX(:q,e.FullName)>0 OR CHARINDEX(:q,r.ICD_Code)>0 OR CHARINDEX(:q,r.Diagnosis)>0)
            ORDER BY r.VisitDate DESC,r.RecordID DESC
            """).param("doctor",scope).param("q",search).query(MedicalRecordRow.class).list();
    }

    public List<MedicalRecordRow> get(int id, int scope) {
        return db.sql(SELECT+" WHERE r.RecordID=:id AND (:doctor=0 OR r.DoctorID=:doctor)").param("doctor",scope).param("id",id)
            .query(MedicalRecordRow.class).list();
    }

    public List<ClinicalOption> doctors(int scope, Integer current) {
        return db.sql("""
            SELECT e.EmpID id,e.FullName label FROM dbo.Employees e
            WHERE (:scope=0 OR e.EmpID=:scope) AND (e.JobTitle=N'Bác sĩ' OR e.EmpID=:existing OR e.EmpID=:scope) ORDER BY e.FullName
            """).param("scope",scope).param("existing",current).query(ClinicalOption.class).list();
    }

    public List<ClinicalOption> patients() {
        return db.sql("SELECT PatientID id,FullName label FROM dbo.Patients ORDER BY FullName").query(ClinicalOption.class).list();
    }

    public List<Map<String,Object>> codes(String current) {
        return db.sql("SELECT ICD_Code id,DiseaseName label FROM dbo.ICD_Dictionary WHERE IsActive=1 OR ICD_Code=:old ORDER BY ICD_Code")
                .param("old",current).query().listOfRows();
    }

    public List<Map<String,Object>> lock(int id, int scope) {
        return db.sql("""
            SELECT PatientID,DoctorID,ICD_Code FROM dbo.MedicalRecords WITH(UPDLOCK,HOLDLOCK)
            WHERE RecordID=:id AND (:doctor=0 OR DoctorID=:doctor)
            """).param("id",id).param("doctor",scope).query().listOfRows();
    }

    public Integer validDoctor(int doctor, Integer previous, int scope) {
        return db.sql("SELECT COUNT(*) FROM dbo.Employees WHERE EmpID=:doctor AND (JobTitle=N'Bác sĩ' OR EmpID=:old OR EmpID=:scoped)")
                .param("doctor",doctor).param("old",previous).param("scoped",scope).query(Integer.class).single();
    }

    public Integer invoiceCount(int id) {
        return db.sql("SELECT COUNT(*) FROM dbo.Invoices WITH(HOLDLOCK) WHERE RecordID=?")
                .param(id).query(Integer.class).single();
    }

    public Integer matches(int appointment, int doctor, int patient) {
        return db.sql("SELECT COUNT(*) FROM dbo.Appointments WITH(HOLDLOCK) WHERE AppID=? AND DoctorID=? AND PatientID=?")
                .param(appointment).param(doctor).param(patient).query(Integer.class).single();
    }

    public Integer validCode(String code, String previous) {
        return db.sql("SELECT COUNT(*) FROM dbo.ICD_Dictionary WHERE ICD_Code=:code AND (IsActive=1 OR ICD_Code=:old)")
                .param("code",code).param("old",previous).query(Integer.class).single();
    }

    public int insert(Map<String,Object> p) {
        return db.sql("""
              INSERT dbo.MedicalRecords(PatientID,DoctorID,AppointmentID,VisitDate,Symptoms,Diagnosis,Conclusion,Notes,RecordType,ICD_Code,
                     BloodPressure,PulseRate,Temperature,Height,Weight,SpO2)
              VALUES(:PatientId,:DoctorId,:AppointmentId,:VisitDate,:Symptoms,:Diagnosis,:Conclusion,:Notes,:RecordType,:IcdCode,
                     :BloodPressure,:PulseRate,:Temperature,:Height,:Weight,:SpO2)
              """).params(p).update();
    }

    public int update(int id, Map<String,Object> p) {
        return db.sql("""
              UPDATE dbo.MedicalRecords SET PatientID=:PatientId,DoctorID=:DoctorId,AppointmentID=:AppointmentId,
                VisitDate=CASE WHEN CONVERT(date,VisitDate)=:VisitDate THEN VisitDate ELSE :VisitDate END,
                Symptoms=:Symptoms,Diagnosis=:Diagnosis,Conclusion=:Conclusion,Notes=:Notes,RecordType=:RecordType,ICD_Code=:IcdCode,
                BloodPressure=:BloodPressure,PulseRate=:PulseRate,Temperature=:Temperature,Height=:Height,Weight=:Weight,SpO2=:SpO2
                WHERE RecordID=:id
              """).params(p).param("id",id).update();
    }

    public int delete(int id) {
        return db.sql("DELETE dbo.MedicalRecords WHERE RecordID=?").param(id).update();
    }
}
