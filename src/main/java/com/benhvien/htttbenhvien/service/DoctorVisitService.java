package com.benhvien.htttbenhvien.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class DoctorVisitService {
    private static final Set<String> ARRIVED = Set.of("CheckedIn","Đã tiếp nhận","Completed","Hoàn thành");
    private final JdbcClient db;
    private final PrescriptionPayments payments;
    public DoctorVisitService(JdbcClient db,PrescriptionPayments payments) { this.db=db; this.payments=payments; }

    public Map<String,Object> queue(int doctor) {
        var now=LocalDateTime.now();
        var today=now.toLocalDate();
        db.sql("""
                UPDATE dbo.Appointments SET Status='Cancelled',Notes=LEFT(CONCAT(NULLIF(Notes,''),CASE WHEN NULLIF(Notes,'') IS NULL THEN '' ELSE ' | ' END,N'Tự động hủy do trễ hẹn qua ngày / quá giờ làm việc'),255)
                WHERE DoctorID=:doctor AND AppDate<:cutoff AND Status IN ('Pending',N'Chờ xác nhận','New',N'Mới',N'Đang chờ','ChoXacNhan','Confirmed',N'Đã xác nhận',N'Xác nhận','DaXacNhan')
                """).param("doctor",doctor).param("cutoff",now.getHour()>=21?today.plusDays(1):today).update();
        return readQueue(doctor, now);
    }

    @Transactional(readOnly = true)
    public Map<String,Object> overview() {
        return readQueue(null, LocalDateTime.now());
    }

    private Map<String,Object> readQueue(Integer doctor, LocalDateTime now) {
        var today = now.toLocalDate();
        var rows=db.sql("""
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
                """).param("arrived",ARRIVED).param("pending",AppointmentService.PENDING).param("cancelled",AppointmentService.CANCELLED).param("now",now).param("allDoctors",doctor == null ? 1 : 0).param("doctor",doctor == null ? 0 : doctor).param("today",today).param("tomorrow",today.plusDays(1)).query().listOfRows();
        var tracking=db.sql("""
                SELECT r.RecordID RecordId,r.AppointmentID AppId,p.FullName PatientName,p.Phone,
                       STRING_AGG(CAST(CONCAT(s.ServiceName,' (',rs.Status,')') AS nvarchar(max)),', ') WITHIN GROUP(ORDER BY rs.RS_ID) OrderedServices,
                       MIN(CASE WHEN rs.Status IN ('HoanThanh',N'Hoàn thành','Completed','Done','DaCoKetQua',N'Đã có kết quả') THEN 1 ELSE 0 END) done
                FROM dbo.MedicalRecords r JOIN dbo.Patients p ON p.PatientID=r.PatientID JOIN dbo.RecordServices rs ON rs.RecordID=r.RecordID JOIN dbo.MedicalServices s ON s.ServiceID=rs.ServiceID
                WHERE (:allDoctors=1 OR r.DoctorID=:doctor) AND r.VisitDate>=:today AND r.VisitDate<:tomorrow GROUP BY r.RecordID,r.AppointmentID,p.FullName,p.Phone ORDER BY r.RecordID
                """).param("allDoctors",doctor == null ? 1 : 0).param("doctor",doctor == null ? 0 : doctor).param("today",today).param("tomorrow",today.plusDays(1)).query().listOfRows();
        var waitingLab=tracking.stream().filter(r->Integer.valueOf(0).equals(r.get("done"))).toList();
        var complete=tracking.stream().filter(r->Integer.valueOf(1).equals(r.get("done"))).toList();
        return Map.of("queue",rows,"waitingLab",waitingLab,"completedLab",complete,"totalPatients",rows.size(),"waiting",
                rows.stream().filter(r->Boolean.FALSE.equals(r.get("IsExamined"))).count(),"waitingLabCount",waitingLab.size(),"completedLabCount",complete.size());
    }

    public int open(int doctor,Integer recordId,Integer appId) {
        if(recordId!=null && recordId>0) { owned(doctor,recordId); return recordId; }
        if(appId==null) throw missing();
        var appointments=db.sql("SELECT PatientID,DoctorID,Status,Reason FROM dbo.Appointments WITH(UPDLOCK,HOLDLOCK) WHERE AppID=?")
                .param(appId).query().listOfRows();
        if(appointments.isEmpty()) throw missing();
        var existing=db.sql("SELECT RecordID,DoctorID FROM dbo.MedicalRecords WHERE AppointmentID=? ORDER BY RecordID DESC").param(appId).query().listOfRows();
        if(!existing.isEmpty()) {
            if(!Integer.valueOf(doctor).equals(existing.getFirst().get("DoctorID"))) throw missing();
            return (Integer)existing.getFirst().get("RecordID");
        }
        var a=appointments.getFirst();
        if(!Integer.valueOf(doctor).equals(a.get("DoctorID"))) throw missing();
        String appointmentStatus = Objects.toString(a.get("Status"),"");
        if (AppointmentService.CANCELLED.contains(appointmentStatus) || AppointmentService.PENDING.contains(appointmentStatus))
            throw new IllegalArgumentException("Lịch hẹn chưa sẵn sàng để khám.");
        return db.sql("""
                INSERT dbo.MedicalRecords(AppointmentID,PatientID,DoctorID,VisitDate,RecordType,Symptoms,Notes)
                OUTPUT inserted.RecordID VALUES(:app,:patient,:doctor,GETDATE(),N'Khám ngoại trú',:reason,'')
                """).param("app",appId).param("patient",a.get("PatientID")).param("doctor",doctor).param("reason",a.get("Reason")).query(Integer.class).single();
    }

    public static ResponseStatusException missing() {return new ResponseStatusException(HttpStatus.NOT_FOUND);}

    Map<String,Object> owned(int doctor,int id) {
        var rows=db.sql("SELECT PatientID,AppointmentID,RecordID FROM dbo.MedicalRecords WITH(UPDLOCK,HOLDLOCK) WHERE RecordID=? AND DoctorID=?")
                .param(id).param(doctor).query().listOfRows();
        if(rows.isEmpty()) throw missing();
        return rows.getFirst();
    }

    @Transactional(readOnly=true)
    public Map<String,Object> view(int doctor,int id,boolean allDoctors,boolean form) {
        var rows=db.sql("""
                SELECT r.*,r.ICD_Code IcdCode,p.FullName PatientName,p.Gender,p.Phone,p.Address,p.CitizenID,p.Occupation,p.BHYT_Code BhytCode,
                       p.FamilyMedicalHistory,p.PersonalMedicalHistory,CONVERT(varchar(10),p.DOB,103) DobText,FORMAT(COALESCE(r.VisitDate,GETDATE()),'dd/MM/yyyy HH:mm') VisitText,
                       e.FullName DoctorName,d.DeptName,d.Location DeptLocation,i.InvoiceID,i.Status InvoiceStatus,COALESCE(i.PatientAmount,i.TotalAmount,0) Amount
                FROM dbo.MedicalRecords r JOIN dbo.Patients p ON p.PatientID=r.PatientID JOIN dbo.Employees e ON e.EmpID=r.DoctorID LEFT JOIN dbo.Departments d ON d.DeptID=r.TargetDeptId
                LEFT JOIN dbo.Invoices i ON i.RecordID=r.RecordID WHERE r.RecordID=:id AND (:admin=1 OR r.DoctorID=:doctor)
                """).param("id",id).param("doctor",doctor).param("admin",allDoctors?1:0).query().listOfRows();
        if(rows.isEmpty()) throw missing();
        var record=rows.getFirst();
        var orders=db.sql("""
                SELECT rs.RS_ID RsId,rs.ServiceID ServiceId,rs.ResultValue,rs.ResultImages,rs.Status,FORMAT(rs.ExecuteDate,'dd/MM/yyyy HH:mm') date,FORMAT(rs.ExecuteDate,'HH:mm dd/MM') emergencyDate,
                       s.ServiceName,s.BasePrice FROM dbo.RecordServices rs JOIN dbo.MedicalServices s ON s.ServiceID=rs.ServiceID WHERE rs.RecordID=? ORDER BY rs.RS_ID
                """).param(id).query().listOfRows();
        Map<String,Object> model=new HashMap<>();
        for (var order : orders) {
            order.put("displayStatus", RecordServiceDirectory.state((String) order.get("Status")));
            order.put("imageLinks", ResultImageLinks.read((String)order.get("ResultImages")));
        }
        model.put("r",record); model.put("orders",orders); model.put("today",LocalDate.now());
        model.put("serviceTotal",orders.stream().map(rs->(BigDecimal)rs.get("BasePrice")).reduce(BigDecimal.ZERO,BigDecimal::add));
        if(form) {
            model.put("icds",db.sql("SELECT ICD_Code code,DiseaseName FROM dbo.ICD_Dictionary WHERE IsActive=1 ORDER BY ICD_Code").query().listOfRows());
            model.put("medicines",db.sql("SELECT MedicineID,MedicineName,StockQuantity,Price FROM dbo.Medicines WHERE COALESCE(IsActive,1)=1 ORDER BY MedicineName").query().listOfRows());
            model.put("services",db.sql("SELECT ServiceID,ServiceName,BasePrice FROM dbo.MedicalServices ORDER BY ServiceName").query().listOfRows());
            model.put("departments",db.sql("SELECT DeptID,DeptName FROM dbo.Departments WHERE DeptTypeID=1 AND DeptID<>1 ORDER BY DeptName").query().listOfRows());
            var prescriptions=db.sql("SELECT PrescriptionID,DoctorID,FORMAT(CreateDate,'dd/MM/yyyy HH:mm') date,Status FROM dbo.Prescriptions WHERE RecordID=? ORDER BY PrescriptionID")
                    .param(id).query().listOfRows();
            model.put("prescriptions",prescriptions);
            var lines=db.sql("""
                    SELECT d.PrescriptionID,d.MedicineID MedicineId,d.Quantity,d.Dosage,m.MedicineName FROM dbo.PrescriptionDetails d JOIN dbo.Prescriptions p ON p.PrescriptionID=d.PrescriptionID
                    JOIN dbo.Medicines m ON m.MedicineID=d.MedicineID WHERE p.RecordID=? ORDER BY d.PrescriptionID,d.MedicineID
                    """).param(id).query().listOfRows();
            var grouped=lines.stream().collect(Collectors.groupingBy(l->l.get("PrescriptionID")));
            model.put("lines",grouped);
            var json=new HashMap<Object,String>();
            var mapper=tools.jackson.databind.json.JsonMapper.builder().build();
            grouped.forEach((key,rowsForOrder)->json.put(key,mapper.writeValueAsString(rowsForOrder)));
            model.put("rxJson",json);
            String status=Objects.toString(record.get("InvoiceStatus"),"");
            model.put("draft",status.isEmpty()||status.equals("ChuaChot"));
            model.put("confirmed",DoctorBilling.UNPAID.contains(status));
            boolean paid=DoctorBilling.PAID.contains(status);
            model.put("paid",paid);
            boolean canPrescribe=Objects.equals(record.get("DoctorID"),doctor) && !"Huy".equals(status)
                    && (!paid || payments.enabled());
            model.put("canPrescribe",canPrescribe);
            Set<Integer> open=paid && canPrescribe ? payments.openPrescriptions((int)record.get("InvoiceID")) : Set.of();
            for(var rx:prescriptions) {
                rx.put("editable",canPrescribe && Objects.equals(rx.get("DoctorID"),doctor)
                        && DoctorBilling.PENDING_RX.contains(Objects.toString(rx.get("Status"),""))
                        && (!paid || open.contains(rx.get("PrescriptionID"))));
            }
        }
        return model;
    }

    public void history(int doctor,int id,int patient,String personal,String family) {
        if(!Integer.valueOf(patient).equals(owned(doctor,id).get("PatientID"))) throw missing();
        db.sql("UPDATE dbo.Patients SET PersonalMedicalHistory=:p,FamilyMedicalHistory=:f WHERE PatientID=:id")
                .param("p",personal).param("f",family).param("id",patient).update();
    }

    public void cancel(int doctor,int app,String reason,boolean admin) {
        if(db.sql("""
                UPDATE dbo.Appointments SET Status='Cancelled',Notes=LEFT(CONCAT(NULLIF(Notes,''),CASE WHEN NULLIF(Notes,'') IS NULL THEN '' ELSE ' | ' END,:reason),255)
                WHERE AppID=:app AND (:admin=1 OR DoctorID=:doctor) AND COALESCE(Status,'') NOT IN (:cancelled) AND COALESCE(Status,'') NOT IN (:arrived)
                """).param("arrived",ARRIVED).param("cancelled",AppointmentService.CANCELLED).param("reason",reason).param("app",app).param("admin",admin?1:0).param("doctor",doctor).update()==0)
            throw new IllegalArgumentException("Lịch hẹn không còn có thể hủy.");
    }
}
