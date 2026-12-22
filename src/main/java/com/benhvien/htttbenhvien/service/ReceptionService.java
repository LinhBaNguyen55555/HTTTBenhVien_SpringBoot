package com.benhvien.htttbenhvien.service;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReceptionService {
    private static final String PENDING = "('Pending',N'Chờ xác nhận','New',N'Mới',N'Đang chờ','ChoXacNhan')";
    private static final String CONFIRMED = "('Confirmed',N'Đã xác nhận',N'Xác nhận','DaXacNhan')";
    private static final String CHECKED = "('CheckedIn',N'Đã tiếp nhận','Completed',N'Hoàn thành')";
    private final JdbcClient db;
    public ReceptionService(JdbcClient db) { this.db=db; }

    public Map<String,Object> dashboard(LocalDateTime now) {
        LocalDate today=now.toLocalDate(), tomorrow=today.plusDays(1);
        db.sql("UPDATE dbo.Appointments SET Status='Cancelled',Notes=LEFT(CONCAT(NULLIF(Notes,''),CASE WHEN NULLIF(Notes,'') IS NULL THEN '' ELSE ' | ' END,N'Tự động hủy do trễ hẹn qua ngày / quá giờ làm việc'),255) WHERE AppDate<:cutoff AND (Status IN "+PENDING+" OR Status IN "+CONFIRMED+")")
                .param("cutoff",now.getHour()>=21?tomorrow:today).update();
        return overview(now);
    }

    @Transactional(readOnly = true)
    public Map<String,Object> overview(LocalDateTime now) {
        LocalDate today=now.toLocalDate(), tomorrow=today.plusDays(1);
        var appointments=db.sql("""
                SELECT a.AppID,a.Reason,a.TimeSlot,FORMAT(a.AppDate,'dd/MM') appDate,p.FullName,p.Phone,e.FullName doctor,
                CASE WHEN a.AppDate>=:today AND a.AppDate<:tomorrow THEN 1 ELSE 0 END today,
                CASE WHEN a.AppDate<:today OR (a.AppDate<:tomorrow AND TRY_CONVERT(time,TRIM(LEFT(a.TimeSlot,CHARINDEX('-',a.TimeSlot+'-')-1)))<CONVERT(time,:now)) THEN 1 ELSE 0 END late,
                CASE WHEN a.Status IN """+" "+PENDING+" THEN 'pending' WHEN a.Status IN "+CONFIRMED+" THEN 'confirmed' WHEN a.Status IN "+CHECKED+" THEN 'checked' WHEN a.Status IN (:cancelled) THEN 'cancelled' ELSE 'other' END state "+
                "FROM dbo.Appointments a JOIN dbo.Patients p ON p.PatientID=a.PatientID LEFT JOIN dbo.Employees e ON e.EmpID=a.DoctorID "+
                "WHERE a.AppDate>=:today AND (a.AppDate<:tomorrow OR a.Status IN "+PENDING+") ORDER BY a.AppDate,a.TimeSlot,a.AppID")
                .param("today",today).param("tomorrow",tomorrow).param("now",now)
                .param("cancelled",AppointmentService.CANCELLED).query().listOfRows();
        var walkins=db.sql("""
                SELECT r.Notes,r.Diagnosis,r.Conclusion,r.VisitDate,FORMAT(r.VisitDate,'HH:mm') time,
                FORMAT(r.VisitDate,'dd/MM/yyyy') day,p.FullName,p.Phone,e.FullName doctor FROM dbo.MedicalRecords r
                JOIN dbo.Patients p ON p.PatientID=r.PatientID LEFT JOIN dbo.Employees e ON e.EmpID=r.DoctorID
                WHERE r.AppointmentID IS NULL AND r.VisitDate>=:today AND r.VisitDate<:tomorrow ORDER BY r.VisitDate DESC
                """).param("today",today).param("tomorrow",tomorrow).query().listOfRows();
        var daily=appointments.stream().filter(a->Integer.valueOf(1).equals(a.get("today"))).toList();
        return Map.of("appointments",appointments,"walkins",walkins,"doctors",doctors(today),
                "totalAppointments",daily.size(),"totalWalkIns",walkins.size(),"totalToday",daily.size()+walkins.size(),
                "totalPending",appointments.stream().filter(a->"pending".equals(a.get("state"))).count(),
                "totalCheckedIn",walkins.size()+daily.stream().filter(a->"checked".equals(a.get("state"))).count(),
                "totalCancelled",daily.stream().filter(a->"cancelled".equals(a.get("state"))).count());
    }

    private List<Map<String,Object>> doctors(LocalDate today) {
        var doctors=db.sql("""
                SELECT DISTINCT e.EmpID,CONCAT(e.FullName,N' - Ca ',s.ShiftType) FullName FROM dbo.DoctorSchedules s
                JOIN dbo.Employees e ON e.EmpID=s.DoctorID WHERE s.WorkDate=? AND s.IsAvailable=1 ORDER BY FullName
                """).param(today).query().listOfRows();
        return doctors.isEmpty()?db.sql("SELECT EmpID,CONCAT(FullName,N' (Bác sĩ phòng khám)') FullName FROM dbo.Employees WHERE JobTitle=N'Bác sĩ' ORDER BY FullName").query().listOfRows():doctors;
    }

    public int confirmAll() {
        return db.sql("UPDATE dbo.Appointments SET Status='Confirmed' WHERE AppDate>=? AND Status IN "+PENDING)
                .param(LocalDate.now()).update();
    }

    public void confirm(int id) {
        if (db.sql("UPDATE dbo.Appointments SET Status='Confirmed' WHERE AppID=? AND Status IN "+PENDING).param(id).update()==0)
            throw new IllegalArgumentException("Lịch hẹn không còn chờ xác nhận.");
    }

    public void cancel(int id,String reason) {
        if(db.sql("UPDATE dbo.Appointments SET Status='Cancelled', Notes=LEFT(CONCAT(NULLIF(Notes,''), CASE WHEN NULLIF(Notes,'') IS NULL THEN '' ELSE ' | ' END,:reason),255) WHERE AppID=:id AND (Status IN "+PENDING+" OR Status IN "+CONFIRMED+")")
                .param("id",id).param("reason",reason).update()==0) throw new IllegalArgumentException("Lịch hẹn không còn có thể hủy.");
    }

    private void requireDoctor(int id) {
        if (doctors(LocalDate.now()).stream().noneMatch(d->Integer.valueOf(id).equals(d.get("EmpID"))))
            throw new IllegalArgumentException("Vui lòng chọn bác sĩ có trong danh sách tiếp nhận.");
    }

    public void checkIn(int id,int doctor) {
        requireDoctor(doctor);
        int recorded=db.sql("""
                INSERT dbo.MedicalRecords(PatientID,DoctorID,AppointmentID,VisitDate,RecordType,Notes)
                SELECT a.PatientID,:doctor,a.AppID,GETDATE(),N'Khám bệnh',a.Reason
                FROM dbo.Appointments a WITH (UPDLOCK,HOLDLOCK) WHERE a.AppID=:id
                AND NOT EXISTS (SELECT 1 FROM dbo.MedicalRecords r WHERE r.AppointmentID=a.AppID)
                AND a.Status IN """+" "+CONFIRMED).param("id",id).param("doctor",doctor).update();
        if(recorded==0) throw new IllegalArgumentException("Lịch hẹn đã được tiếp nhận hoặc chưa được xác nhận.");
        db.sql("UPDATE dbo.Appointments SET Status='CheckedIn' WHERE AppID=?").param(id).update();
    }

    public void walkIn(Map<String,String> form,LocalDate dob,int doctor) {
        String name=form.getOrDefault("FullName","").strip(),phone=form.getOrDefault("PhoneNumber","").strip();
        if (name.isEmpty() || phone.isEmpty()) throw new IllegalArgumentException("Vui lòng nhập họ tên và số điện thoại.");
        requireDoctor(doctor);
        var patients=db.sql("SELECT PatientID FROM dbo.Patients WITH (UPDLOCK,HOLDLOCK) WHERE Phone=? ORDER BY PatientID").param(phone).query(Integer.class).list();
        if(patients.size()>1) throw new IllegalArgumentException("Có nhiều hồ sơ cùng số điện thoại. Vui lòng kiểm tra danh sách bệnh nhân trước khi tiếp nhận.");
        Map<String,Object> values=new HashMap<>();
        values.put("name",name); values.put("phone",phone); values.put("dob",dob); values.put("gender","Nam".equals(form.get("Gender")));
        for(String field:List.of("Address","CitizenId","Email","Occupation","WorkplaceOrSchool","BhytCode")) {
            String v=form.get(field);
            values.put(field,v==null||v.isBlank()?null:v.strip());
        }
        int id;
        if(patients.isEmpty()) {
            id=db.sql("""
                    INSERT dbo.Patients(FullName,Phone,DOB,Gender,Address,CitizenID,Email,Occupation,WorkplaceOrSchool,BHYT_Code)
                    OUTPUT inserted.PatientID VALUES(:name,:phone,:dob,:gender,COALESCE(:Address,N'Khách vãng lai'),:CitizenId,:Email,:Occupation,:WorkplaceOrSchool,:BhytCode)
                    """).params(values).query(Integer.class).single();
        } else {
            id=patients.getFirst();
            int updated=db.sql("""
                    UPDATE dbo.Patients SET FullName=:name,DOB=:dob,Gender=:gender,Address=COALESCE(:Address,Address),
                    CitizenID=COALESCE(:CitizenId,CitizenID),Email=COALESCE(:Email,Email),Occupation=COALESCE(:Occupation,Occupation),
                    WorkplaceOrSchool=COALESCE(:WorkplaceOrSchool,WorkplaceOrSchool),BHYT_Code=COALESCE(:BhytCode,BHYT_Code)
                    WHERE PatientID=:id AND FullName=:name AND DOB=:dob
                      AND (CitizenID IS NULL OR CitizenID=COALESCE(:CitizenId,CitizenID))
                      AND (BHYT_Code IS NULL OR BHYT_Code=COALESCE(:BhytCode,BHYT_Code))
                    """).params(values).param("id",id).update();
            if (updated == 0) throw new IllegalArgumentException(
                    "Thông tin khác hồ sơ cùng số điện thoại. Vui lòng xác minh trong danh sách bệnh nhân trước khi tiếp nhận.");
        }
        db.sql("INSERT dbo.MedicalRecords(PatientID,DoctorID,VisitDate,RecordType,Notes) VALUES(:patient,:doctor,GETDATE(),N'Khám trực tiếp',:reason)")
                .param("patient",id).param("doctor",doctor).param("reason",form.get("Reason"),java.sql.Types.NVARCHAR).update();
    }
}
