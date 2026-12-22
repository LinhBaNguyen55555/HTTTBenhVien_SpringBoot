package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.DoctorQueue;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class DoctorVisitRepository {
    private final JdbcClient db;

    public int expire(int doctor, LocalDate cutoff) {
        return db.sql("""
                UPDATE dbo.Appointments SET Status='Cancelled',Notes=LEFT(CONCAT(NULLIF(Notes,''),CASE WHEN NULLIF(Notes,'') IS NULL THEN '' ELSE ' | ' END,N'Tự động hủy do trễ hẹn qua ngày / quá giờ làm việc'),255)
                WHERE DoctorID=:doctor AND AppDate<:cutoff AND Status IN ('Pending',N'Chờ xác nhận','New',N'Mới',N'Đang chờ','ChoXacNhan','Confirmed',N'Đã xác nhận',N'Xác nhận','DaXacNhan')
                """).param("doctor",doctor).param("cutoff",cutoff).update();
    }

    public List<DoctorQueue.Visit> queue(Integer doctor, LocalDate today, LocalDateTime now, Set<String> arrived, Set<String> pending, Set<String> cancelled) {
        return db.sql("""
                SELECT q.*,p.FullName PatientName,p.Phone,p.Gender,
                       CAST(CASE WHEN q.IsExamined=0 AND q.AppId IS NOT NULL AND COALESCE(q.appointmentStatus,'') NOT IN (:arrived) AND TRY_CONVERT(time,LEFT(q.TimeSlot,CHARINDEX('-',q.TimeSlot+'-')-1))<CONVERT(time,:now) THEN 1 ELSE 0 END AS bit) IsLate
                FROM (
                  SELECT a.AppID AppId,r.RecordID RecordId,a.PatientID PatientId,COALESCE(a.TimeSlot,N'Lịch hẹn') TimeSlot,
                         a.Reason,N'Lịch hẹn' Type,a.CreatedDate registerTime,a.Status appointmentStatus,
                         CAST(CASE WHEN COALESCE(NULLIF(r.Diagnosis,''),NULLIF(r.Conclusion,'')) IS NULL THEN 0 ELSE 1 END AS bit) IsExamined
                  FROM dbo.Appointments a OUTER APPLY (SELECT TOP(1) m.RecordID,m.DoctorID,m.Diagnosis,m.Conclusion
                       FROM dbo.MedicalRecords m WHERE m.AppointmentID=a.AppID ORDER BY m.RecordID DESC) r
                  WHERE (:allDoctors=1 OR COALESCE(r.DoctorID,a.DoctorID)=:doctor) AND a.AppDate>=:today AND a.AppDate<:tomorrow AND COALESCE(a.Status,'') NOT IN (:cancelled)
                    AND COALESCE(a.Status,'') NOT IN (:pending)
                  UNION ALL
                  SELECT NULL,r.RecordID,r.PatientID,N'Khám trực tiếp',r.Notes,N'Khám trực tiếp',r.VisitDate,NULL,
                         CAST(CASE WHEN COALESCE(NULLIF(r.Diagnosis,''),NULLIF(r.Conclusion,'')) IS NULL THEN 0 ELSE 1 END AS bit)
                  FROM dbo.MedicalRecords r WHERE (:allDoctors=1 OR r.DoctorID=:doctor) AND r.AppointmentID IS NULL AND r.VisitDate>=:today AND r.VisitDate<:tomorrow
                ) q JOIN dbo.Patients p ON p.PatientID=q.PatientId ORDER BY q.IsExamined,q.TimeSlot,q.registerTime
                """).param("arrived",arrived).param("pending",pending).param("cancelled",cancelled).param("now",now).param("allDoctors",doctor == null ? 1 : 0).param("doctor",doctor == null ? 0 : doctor).param("today",today).param("tomorrow",today.plusDays(1)).query(DoctorQueue.Visit.class).list();
    }

    public List<DoctorQueue.LabFollowUp> labFollowUp(Integer doctor, LocalDate today) {
        return db.sql("""
                SELECT r.RecordID RecordId,r.AppointmentID AppId,p.FullName PatientName,p.Phone,
                       STRING_AGG(CAST(CONCAT(s.ServiceName,' (',rs.Status,')') AS nvarchar(max)),', ') WITHIN GROUP(ORDER BY rs.RS_ID) OrderedServices,
                       MIN(CASE WHEN rs.Status IN ('HoanThanh',N'Hoàn thành','Completed','Done','DaCoKetQua',N'Đã có kết quả') THEN 1 ELSE 0 END) done
                FROM dbo.MedicalRecords r JOIN dbo.Patients p ON p.PatientID=r.PatientID JOIN dbo.RecordServices rs ON rs.RecordID=r.RecordID JOIN dbo.MedicalServices s ON s.ServiceID=rs.ServiceID
                WHERE (:allDoctors=1 OR r.DoctorID=:doctor) AND r.VisitDate>=:today AND r.VisitDate<:tomorrow GROUP BY r.RecordID,r.AppointmentID,p.FullName,p.Phone ORDER BY r.RecordID
                """).param("allDoctors",doctor == null ? 1 : 0).param("doctor",doctor == null ? 0 : doctor).param("today",today).param("tomorrow",today.plusDays(1)).query(DoctorQueue.LabFollowUp.class).list();
    }

    public List<Map<String,Object>> lockAppointment(int appId) {
        return db.sql("SELECT PatientID,DoctorID,Status,Reason FROM dbo.Appointments WITH(UPDLOCK,HOLDLOCK) WHERE AppID=?")
                .param(appId).query().listOfRows();
    }

    public List<Map<String,Object>> recordsForAppointment(int appId) {
        return db.sql("SELECT RecordID,DoctorID FROM dbo.MedicalRecords WHERE AppointmentID=? ORDER BY RecordID DESC").param(appId).query().listOfRows();
    }

    public Integer openRecord(int appId, int doctor, int patient, String reason) {
        return db.sql("""
                INSERT dbo.MedicalRecords(AppointmentID,PatientID,DoctorID,VisitDate,RecordType,Symptoms,Notes)
                OUTPUT inserted.RecordID VALUES(:app,:patient,:doctor,GETDATE(),N'Khám ngoại trú',:reason,'')
                """).param("app",appId).param("patient",patient).param("doctor",doctor).param("reason",reason).query(Integer.class).single();
    }

    public List<Map<String,Object>> lockOwned(int doctor, int id) {
        return db.sql("SELECT PatientID,AppointmentID,RecordID FROM dbo.MedicalRecords WITH(UPDLOCK,HOLDLOCK) WHERE RecordID=? AND DoctorID=?")
                .param(id).param(doctor).query().listOfRows();
    }

    public List<Map<String,Object>> view(int doctor, int id, boolean allDoctors) {
        return db.sql("""
                SELECT r.*,r.ICD_Code IcdCode,p.FullName PatientName,p.Gender,p.Phone,p.Address,p.CitizenID,p.Occupation,p.BHYT_Code BhytCode,
                       p.FamilyMedicalHistory,p.PersonalMedicalHistory,CONVERT(varchar(10),p.DOB,103) DobText,FORMAT(COALESCE(r.VisitDate,GETDATE()),'dd/MM/yyyy HH:mm') VisitText,
                       e.FullName DoctorName,d.DeptName,d.Location DeptLocation,i.InvoiceID,i.Status InvoiceStatus,COALESCE(i.PatientAmount,i.TotalAmount,0) Amount
                FROM dbo.MedicalRecords r JOIN dbo.Patients p ON p.PatientID=r.PatientID JOIN dbo.Employees e ON e.EmpID=r.DoctorID LEFT JOIN dbo.Departments d ON d.DeptID=r.TargetDeptId
                LEFT JOIN dbo.Invoices i ON i.RecordID=r.RecordID WHERE r.RecordID=:id AND (:admin=1 OR r.DoctorID=:doctor)
                """).param("id",id).param("doctor",doctor).param("admin",allDoctors?1:0).query().listOfRows();
    }

    public List<Map<String,Object>> orders(int id) {
        return db.sql("""
                SELECT rs.RS_ID RsId,rs.ServiceID ServiceId,rs.ResultValue,rs.ResultImages,rs.Status,FORMAT(rs.ExecuteDate,'dd/MM/yyyy HH:mm') date,FORMAT(rs.ExecuteDate,'HH:mm dd/MM') emergencyDate,
                       s.ServiceName,s.BasePrice FROM dbo.RecordServices rs JOIN dbo.MedicalServices s ON s.ServiceID=rs.ServiceID WHERE rs.RecordID=? ORDER BY rs.RS_ID
                """).param(id).query().listOfRows();
    }

    public List<Map<String,Object>> activeCodes() {
        return db.sql("SELECT ICD_Code code,DiseaseName FROM dbo.ICD_Dictionary WHERE IsActive=1 ORDER BY ICD_Code").query().listOfRows();
    }

    public List<Map<String,Object>> medicines() {
        return db.sql("SELECT MedicineID,MedicineName,StockQuantity,Price FROM dbo.Medicines WHERE COALESCE(IsActive,1)=1 ORDER BY MedicineName").query().listOfRows();
    }

    public List<Map<String,Object>> services() {
        return db.sql("SELECT ServiceID,ServiceName,BasePrice FROM dbo.MedicalServices ORDER BY ServiceName").query().listOfRows();
    }

    public List<Map<String,Object>> departments() {
        return db.sql("SELECT DeptID,DeptName FROM dbo.Departments WHERE DeptTypeID=1 AND DeptID<>1 ORDER BY DeptName").query().listOfRows();
    }

    public List<Map<String,Object>> prescriptions(int id) {
        return db.sql("SELECT PrescriptionID,DoctorID,FORMAT(CreateDate,'dd/MM/yyyy HH:mm') date,Status FROM dbo.Prescriptions WHERE RecordID=? ORDER BY PrescriptionID")
                    .param(id).query().listOfRows();
    }

    public List<Map<String,Object>> lines(int id) {
        return db.sql("""
                    SELECT d.PrescriptionID,d.MedicineID MedicineId,d.Quantity,d.Dosage,m.MedicineName FROM dbo.PrescriptionDetails d JOIN dbo.Prescriptions p ON p.PrescriptionID=d.PrescriptionID
                    JOIN dbo.Medicines m ON m.MedicineID=d.MedicineID WHERE p.RecordID=? ORDER BY d.PrescriptionID,d.MedicineID
                    """).param(id).query().listOfRows();
    }

    public int updateHistory(int patient, String personal, String family) {
        return db.sql("UPDATE dbo.Patients SET PersonalMedicalHistory=:p,FamilyMedicalHistory=:f WHERE PatientID=:id")
                .param("p",personal).param("f",family).param("id",patient).update();
    }

    public int cancel(int doctor, int app, String reason, boolean admin, Set<String> arrived, Set<String> cancelled) {
        return db.sql("""
                UPDATE dbo.Appointments SET Status='Cancelled',Notes=LEFT(CONCAT(NULLIF(Notes,''),CASE WHEN NULLIF(Notes,'') IS NULL THEN '' ELSE ' | ' END,:reason),255)
                WHERE AppID=:app AND (:admin=1 OR DoctorID=:doctor) AND COALESCE(Status,'') NOT IN (:cancelled) AND COALESCE(Status,'') NOT IN (:arrived)
                """).param("arrived",arrived).param("cancelled",cancelled).param("reason",reason).param("app",app).param("admin",admin?1:0).param("doctor",doctor).update();
    }
}
