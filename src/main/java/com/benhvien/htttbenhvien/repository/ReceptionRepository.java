package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.ReceptionBoard;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ReceptionRepository {
    private final JdbcClient db;

    private static final String PENDING = "('Pending',N'Chờ xác nhận','New',N'Mới',N'Đang chờ','ChoXacNhan')";
    private static final String CONFIRMED = "('Confirmed',N'Đã xác nhận',N'Xác nhận','DaXacNhan')";
    private static final String CHECKED = "('CheckedIn',N'Đã tiếp nhận','Completed',N'Hoàn thành')";
    public int expire(LocalDate cutoff) {
        return db.sql("UPDATE dbo.Appointments SET Status='Cancelled',Notes=LEFT(CONCAT(NULLIF(Notes,''),CASE WHEN NULLIF(Notes,'') IS NULL THEN '' ELSE ' | ' END,N'Tự động hủy do trễ hẹn qua ngày / quá giờ làm việc'),255) WHERE AppDate<:cutoff AND (Status IN "+PENDING+" OR Status IN "+CONFIRMED+")")
                .param("cutoff",cutoff).update();
    }

    public List<ReceptionBoard.Appointment> appointments(LocalDate today, LocalDate tomorrow, LocalDateTime now, Set<String> cancelled) {
        return db.sql("""
                SELECT a.AppID,a.Reason,a.TimeSlot,FORMAT(a.AppDate,'dd/MM') appDate,p.FullName,p.Phone,e.FullName doctor,
                CASE WHEN a.AppDate>=:today AND a.AppDate<:tomorrow THEN 1 ELSE 0 END today,
                CASE WHEN a.AppDate<:today OR (a.AppDate<:tomorrow AND TRY_CONVERT(time,TRIM(LEFT(a.TimeSlot,CHARINDEX('-',a.TimeSlot+'-')-1)))<CONVERT(time,:now)) THEN 1 ELSE 0 END late,
                CASE WHEN a.Status IN """+" "+PENDING+" THEN 'pending' WHEN a.Status IN "+CONFIRMED+" THEN 'confirmed' WHEN a.Status IN "+CHECKED+" THEN 'checked' WHEN a.Status IN (:cancelled) THEN 'cancelled' ELSE 'other' END state "+
                "FROM dbo.Appointments a JOIN dbo.Patients p ON p.PatientID=a.PatientID LEFT JOIN dbo.Employees e ON e.EmpID=a.DoctorID "+
                "WHERE a.AppDate>=:today AND (a.AppDate<:tomorrow OR a.Status IN "+PENDING+") ORDER BY a.AppDate,a.TimeSlot,a.AppID")
                .param("today",today).param("tomorrow",tomorrow).param("now",now)
                .param("cancelled",cancelled).query(ReceptionBoard.Appointment.class).list();
    }

    public List<ReceptionBoard.WalkIn> walkIns(LocalDate today, LocalDate tomorrow) {
        return db.sql("""
                SELECT r.Notes,r.Diagnosis,r.Conclusion,r.VisitDate,FORMAT(r.VisitDate,'HH:mm') time,
                FORMAT(r.VisitDate,'dd/MM/yyyy') day,p.FullName,p.Phone,e.FullName doctor FROM dbo.MedicalRecords r
                JOIN dbo.Patients p ON p.PatientID=r.PatientID LEFT JOIN dbo.Employees e ON e.EmpID=r.DoctorID
                WHERE r.AppointmentID IS NULL AND r.VisitDate>=:today AND r.VisitDate<:tomorrow ORDER BY r.VisitDate DESC
                """).param("today",today).param("tomorrow",tomorrow).query(ReceptionBoard.WalkIn.class).list();
    }

    public List<ReceptionBoard.Doctor> onDuty(LocalDate today) {
        return db.sql("""
                SELECT DISTINCT e.EmpID,CONCAT(e.FullName,N' - Ca ',s.ShiftType) FullName FROM dbo.DoctorSchedules s
                JOIN dbo.Employees e ON e.EmpID=s.DoctorID WHERE s.WorkDate=? AND s.IsAvailable=1 ORDER BY FullName
                """).param(today).query(ReceptionBoard.Doctor.class).list();
    }

    public List<ReceptionBoard.Doctor> doctors() {
        return db.sql("SELECT EmpID,CONCAT(FullName,N' (Bác sĩ phòng khám)') FullName FROM dbo.Employees WHERE JobTitle=N'Bác sĩ' ORDER BY FullName").query(ReceptionBoard.Doctor.class).list();
    }

    public record PendingVisit(int id, Integer doctor, java.sql.Date day, String slot, Integer schedule) {}

    public List<PendingVisit> pending(Integer id, LocalDate today) {
        return db.sql("""
                SELECT AppID id,DoctorID doctor,CONVERT(date,AppDate) day,TimeSlot slot,ScheduleID schedule
                FROM dbo.Appointments WITH(UPDLOCK,HOLDLOCK)
                WHERE (:id IS NULL OR AppID=:id) AND AppDate>=:today AND Status IN """ + " " + PENDING +
                " ORDER BY DoctorID,AppDate,AppID").param("id",id,java.sql.Types.INTEGER)
                .param("today",today).query(PendingVisit.class).list();
    }

    public int confirm(int id) {
        return db.sql("UPDATE dbo.Appointments SET Status='Confirmed' WHERE AppID=? AND Status IN "+PENDING).param(id).update();
    }

    public int cancel(int id, String reason) {
        return db.sql("UPDATE dbo.Appointments SET Status='Cancelled', Notes=LEFT(CONCAT(NULLIF(Notes,''), CASE WHEN NULLIF(Notes,'') IS NULL THEN '' ELSE ' | ' END,:reason),255) WHERE AppID=:id AND (Status IN "+PENDING+" OR Status IN "+CONFIRMED+")")
                .param("id",id).param("reason",reason).update();
    }

    public int checkIn(int id, int doctor) {
        return db.sql("""
                INSERT dbo.MedicalRecords(PatientID,DoctorID,AppointmentID,VisitDate,RecordType,Notes)
                SELECT a.PatientID,:doctor,a.AppID,GETDATE(),N'Khám bệnh',a.Reason
                FROM dbo.Appointments a WITH (UPDLOCK,HOLDLOCK) WHERE a.AppID=:id
                AND a.AppDate>=CONVERT(date,GETDATE()) AND a.AppDate<DATEADD(day,1,CONVERT(date,GETDATE()))
                AND NOT EXISTS (SELECT 1 FROM dbo.MedicalRecords r WHERE r.AppointmentID=a.AppID)
                AND a.Status IN """+" "+CONFIRMED).param("id",id).param("doctor",doctor).update();
    }

    public int markArrived(int id) {
        return db.sql("UPDATE dbo.Appointments SET Status='CheckedIn' WHERE AppID=?").param(id).update();
    }

    public List<Integer> lockByPhone(String phone) {
        return db.sql("SELECT PatientID FROM dbo.Patients WITH (UPDLOCK,HOLDLOCK) WHERE Phone=? ORDER BY PatientID").param(phone).query(Integer.class).list();
    }

    public Integer insertPatient(Map<String,Object> values) {
        return db.sql("""
                    INSERT dbo.Patients(FullName,Phone,DOB,Gender,Address,CitizenID,Email,Occupation,WorkplaceOrSchool,BHYT_Code)
                    OUTPUT inserted.PatientID VALUES(:name,:phone,:dob,:gender,COALESCE(:Address,N'Khách vãng lai'),:CitizenId,:Email,:Occupation,:WorkplaceOrSchool,:BhytCode)
                    """).params(values).query(Integer.class).single();
    }

    public int updatePatient(Map<String,Object> values, int id) {
        return db.sql("""
                    UPDATE dbo.Patients SET FullName=:name,DOB=:dob,Gender=:gender,Address=COALESCE(:Address,Address),
                    CitizenID=COALESCE(:CitizenId,CitizenID),Email=COALESCE(:Email,Email),Occupation=COALESCE(:Occupation,Occupation),
                    WorkplaceOrSchool=COALESCE(:WorkplaceOrSchool,WorkplaceOrSchool),BHYT_Code=COALESCE(:BhytCode,BHYT_Code)
                    WHERE PatientID=:id AND FullName=:name AND DOB=:dob
                      AND (CitizenID IS NULL OR CitizenID=COALESCE(:CitizenId,CitizenID))
                      AND (BHYT_Code IS NULL OR BHYT_Code=COALESCE(:BhytCode,BHYT_Code))
                    """).params(values).param("id",id).update();
    }

    public int insertVisit(int id, int doctor, String reason) {
        return db.sql("INSERT dbo.MedicalRecords(PatientID,DoctorID,VisitDate,RecordType,Notes) VALUES(:patient,:doctor,GETDATE(),N'Khám trực tiếp',:reason)")
                .param("patient",id).param("doctor",doctor).param("reason",reason,java.sql.Types.NVARCHAR).update();
    }
}
