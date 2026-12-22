package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.security.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MedicalRecordService {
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

    public MedicalRecordService(JdbcClient db) { this.db=db; }

    private int scope(HospitalPrincipal user) {
        if (user.role()!=Workspace.DOCTOR) return 0;
        if (user.employeeId()==null || user.employeeId()<1) throw DoctorVisitService.missing();
        return user.employeeId();
    }

    public List<Map<String,Object>> find(String search,HospitalPrincipal user) {
        return db.sql(SELECT+"""
            WHERE (:doctor=0 OR r.DoctorID=:doctor) AND (:q='' OR CHARINDEX(:q,p.FullName)>0 OR
                  CHARINDEX(:q,e.FullName)>0 OR CHARINDEX(:q,r.ICD_Code)>0 OR CHARINDEX(:q,r.Diagnosis)>0)
            ORDER BY r.VisitDate DESC,r.RecordID DESC
            """).param("doctor",scope(user)).param("q",search).query().listOfRows();
    }

    public Map<String,Object> get(int id,HospitalPrincipal user) {
        return db.sql(SELECT+" WHERE r.RecordID=:id AND (:doctor=0 OR r.DoctorID=:doctor)").param("doctor",scope(user)).param("id",id)
            .query().listOfRows().stream().findFirst().orElseThrow(DoctorVisitService::missing);
    }

    public Map<String,Object> options(HospitalPrincipal user,Map<String,Object> original) {
        var doctors=db.sql("""
            SELECT e.EmpID id,e.FullName label FROM dbo.Employees e
            WHERE (:scope=0 OR e.EmpID=:scope) AND (e.JobTitle=N'Bác sĩ' OR e.EmpID=:existing OR e.EmpID=:scope) ORDER BY e.FullName
            """).param("scope",scope(user)).param("existing",original.get("DoctorId")).query().listOfRows();
        return Map.of("patients",db.sql("SELECT PatientID id,FullName label FROM dbo.Patients ORDER BY FullName").query().listOfRows(),
             "doctors",doctors,"codes",db.sql("SELECT ICD_Code id,DiseaseName label FROM dbo.ICD_Dictionary WHERE IsActive=1 OR ICD_Code=:old ORDER BY ICD_Code")
                .param("old",original.get("IcdCode")).query().listOfRows());
    }

    private Map<String,Object> lock(int id,HospitalPrincipal user) {
        return db.sql("""
            SELECT PatientID,DoctorID,ICD_Code FROM dbo.MedicalRecords WITH(UPDLOCK,HOLDLOCK)
            WHERE RecordID=:id AND (:doctor=0 OR DoctorID=:doctor)
            """).param("id",id).param("doctor",scope(user)).query().listOfRows().stream().findFirst().orElseThrow(DoctorVisitService::missing);
    }

    private static String field(Map<String,String> form,String key) {
        String value=form.get(key);
        return value==null || value.isBlank()?null:value.strip();
    }
    private static Integer integer(String v) {return v==null?null:Integer.valueOf(v);}

    @Transactional
    public void save(Integer id,Map<String,String> form,HospitalPrincipal user) {
        var old=id==null?Map.of():lock(id,user);
        var p=VitalSigns.fromForm(form);
        for(String k:List.of("Symptoms","Diagnosis","Conclusion","Notes","RecordType","IcdCode"))
            p.put(k,field(form,k));
        if(p.get("Symptoms")==null || p.get("Diagnosis")==null) throw new IllegalArgumentException("Vui lòng nhập triệu chứng và chẩn đoán.");
        Integer patient,doctor,appointment;
        try {
            patient=integer(field(form,"PatientId"));doctor=integer(field(form,"DoctorId"));appointment=integer(field(form,"AppointmentId"));
            p.put("VisitDate",LocalDate.parse(form.getOrDefault("VisitDate",LocalDate.now().toString())));
        } catch(NumberFormatException|java.time.format.DateTimeParseException ex) {
            throw new IllegalArgumentException("Vui lòng kiểm tra ngày khám, mã lịch hẹn và các chỉ số sinh tồn.");
        }
        if(patient==null || doctor==null || (scope(user)!=0 && !doctor.equals(scope(user))))
            throw new IllegalArgumentException("Vui lòng chọn bệnh nhân và bác sĩ phụ trách hợp lệ.");
        if (db.sql("SELECT COUNT(*) FROM dbo.Employees WHERE EmpID=:doctor AND (JobTitle=N'Bác sĩ' OR EmpID=:old OR EmpID=:scoped)")
                .param("doctor",doctor).param("old",old.get("DoctorID")).param("scoped",scope(user)).query(Integer.class).single()!=1)
            throw new IllegalArgumentException("Bác sĩ không có trong danh sách.");
        if (id!=null && !patient.equals(old.get("PatientID")) &&
            db.sql("SELECT COUNT(*) FROM dbo.Invoices WITH(HOLDLOCK) WHERE RecordID=?")
                .param(id).query(Integer.class).single()>0)
            throw new IllegalArgumentException("Không thể đổi bệnh nhân của bệnh án đã có hóa đơn.");
        if (appointment!=null && db.sql("SELECT COUNT(*) FROM dbo.Appointments WITH(HOLDLOCK) WHERE AppID=? AND DoctorID=? AND PatientID=?")
                .param(appointment).param(doctor).param(patient).query(Integer.class).single()!=1)
            throw new IllegalArgumentException("Lịch hẹn không thuộc bệnh nhân và bác sĩ đã chọn.");
        if (p.get("IcdCode")!=null && db.sql("SELECT COUNT(*) FROM dbo.ICD_Dictionary WHERE ICD_Code=:code AND (IsActive=1 OR ICD_Code=:old)")
                .param("code",p.get("IcdCode")).param("old",old.get("ICD_Code")).query(Integer.class).single()!=1)
            throw new IllegalArgumentException("Mã ICD không còn khả dụng.");
        p.put("PatientId",patient);p.put("DoctorId",doctor);p.put("AppointmentId",appointment);
        if(id==null) {
            db.sql("""
              INSERT dbo.MedicalRecords(PatientID,DoctorID,AppointmentID,VisitDate,Symptoms,Diagnosis,Conclusion,Notes,RecordType,ICD_Code,
                     BloodPressure,PulseRate,Temperature,Height,Weight,SpO2)
              VALUES(:PatientId,:DoctorId,:AppointmentId,:VisitDate,:Symptoms,:Diagnosis,:Conclusion,:Notes,:RecordType,:IcdCode,
                     :BloodPressure,:PulseRate,:Temperature,:Height,:Weight,:SpO2)
              """).params(p).update();
        } else {
            db.sql("""
              UPDATE dbo.MedicalRecords SET PatientID=:PatientId,DoctorID=:DoctorId,AppointmentID=:AppointmentId,
                VisitDate=CASE WHEN CONVERT(date,VisitDate)=:VisitDate THEN VisitDate ELSE :VisitDate END,
                Symptoms=:Symptoms,Diagnosis=:Diagnosis,Conclusion=:Conclusion,Notes=:Notes,RecordType=:RecordType,ICD_Code=:IcdCode,
                BloodPressure=:BloodPressure,PulseRate=:PulseRate,Temperature=:Temperature,Height=:Height,Weight=:Weight,SpO2=:SpO2
                WHERE RecordID=:id
              """).params(p).param("id",id).update();
        }
    }

    @Transactional
    public void delete(int id,HospitalPrincipal user) {
        lock(id,user);
        db.sql("DELETE dbo.MedicalRecords WHERE RecordID=?").param(id).update();
    }
}
