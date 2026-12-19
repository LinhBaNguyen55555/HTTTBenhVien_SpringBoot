package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.security.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppointmentService {
    static final Set<String> PENDING = Set.of("Pending","Chờ xác nhận","New","Mới","Đang chờ","ChoXacNhan");
    static final Set<String> CANCELLED = Set.of("Cancelled","Canceled","Huy","DaHuy","Đã hủy");
    private final JdbcClient db;
    private static final String SELECT="""
            SELECT a.*,p.FullName patientName,p.Phone,p.Gender,e.FullName doctorName,e.Specialty,e.AvatarUrl,
                   FORMAT(a.CreatedDate,'dd/MM/yyyy HH:mm') created,CONVERT(char(10),a.AppDate,103) date
            FROM dbo.Appointments a LEFT JOIN dbo.Patients p ON p.PatientID=a.PatientID
            LEFT JOIN dbo.Employees e ON e.EmpID=a.DoctorID
            """;
    private static final Map<String,List<String>> SLOTS=Map.of(
            "Sáng",List.of("07:30","08:00","08:30","09:00","09:30","10:00","10:30","11:00"),
            "Chiều",List.of("13:30","14:00","14:30","15:00","15:30","16:00","16:30","17:00"),
            "Tối",List.of("18:00","18:30","19:00","19:30","20:00","20:30"));

    public AppointmentService(JdbcClient db) {this.db=db;}

    private static int scope(HospitalPrincipal user) {
        if (user.role()!=Workspace.DOCTOR) return 0;
        if (user.employeeId()==null || user.employeeId()<1) throw DoctorVisitService.missing();
        return user.employeeId();
    }

    public List<Map<String,Object>> list(String search,String status,HospitalPrincipal user) {
        return db.sql(SELECT+"""
                WHERE (:doc=0 OR a.DoctorID=:doc) AND (:s='' OR CHARINDEX(:s,p.FullName)>0 OR CHARINDEX(:s,e.FullName)>0)
                AND (:status='' OR a.Status=:status) ORDER BY a.AppDate DESC,a.AppID DESC
                """).param("doc",scope(user)).param("s",search).param("status",status).query().listOfRows().stream()
                    .map(PublicDirectory::withAvatar).toList();
    }

    public Map<String,Object> get(int id,HospitalPrincipal user) {
        return db.sql(SELECT+" WHERE a.AppID=:id AND (:d=0 OR a.DoctorID=:d)").param("id",id).param("d",scope(user))
                 .query().listOfRows().stream().findFirst().orElseThrow(DoctorVisitService::missing);
    }

    public Map<String,Object> options(boolean edit,Integer selected,HospitalPrincipal user) {
        String available=edit?"(s.WorkDate>=CONVERT(date,GETDATE()) OR s.ScheduleID=:selected)":"s.IsAvailable=1 AND NOT "
                + DoctorScheduleService.ENDED + " AND (s.MaxAppointments IS NULL OR s.MaxAppointments > "
                + DoctorScheduleService.BOOKED + ")";
        var query=db.sql("""
                    SELECT s.ScheduleID id,CONCAT(e.FullName,' - ',CONVERT(char(10),s.WorkDate,103),N' - Ca ',s.ShiftType) label
                    FROM dbo.DoctorSchedules s JOIN dbo.Employees e ON e.EmpID=s.DoctorID WHERE (:doc=0 OR s.DoctorID=:doc) AND
                    """+available+" ORDER BY s.WorkDate "+(edit?"DESC":"ASC")+",s.ScheduleID").param("doc",scope(user));
        if(edit) query=query.param("selected",selected);
        return Map.of("patients",db.sql("SELECT PatientID id,FullName label FROM dbo.Patients ORDER BY FullName").query().listOfRows(),
                      "schedules",query.query().listOfRows());
    }

    public List<String> slots(int scheduleId,HospitalPrincipal user) {
        return db.sql("SELECT ShiftType FROM dbo.DoctorSchedules WHERE ScheduleID=:id AND (:doc=0 OR DoctorID=:doc)")
                 .param("id",scheduleId).param("doc",scope(user)).query(String.class).optional()
                 .map(shift->SLOTS.getOrDefault(shift,List.of())).orElse(List.of());
    }

    private Map<String,Object> lock(int id,HospitalPrincipal user) {
        return db.sql("SELECT Status,ScheduleID,TimeSlot FROM dbo.Appointments WITH(UPDLOCK,HOLDLOCK) WHERE AppID=:id AND (:doc=0 OR DoctorID=:doc)")
                 .param("id",id).param("doc",scope(user)).query().listOfRows().stream().findFirst().orElseThrow(DoctorVisitService::missing);
    }

    @Transactional
    public void save(Integer id,Map<String,String> form,HospitalPrincipal user) {
        var old=id==null?Map.of():lock(id,user);
        String which=form.getOrDefault("ScheduleId",""),slot=form.getOrDefault("TimeSlot",""),status=form.getOrDefault("Status","New");
        String reason=form.getOrDefault("Reason","").strip(),notes=form.getOrDefault("Notes","").strip();
        if (reason.isBlank() || reason.length()>255) throw new IllegalArgumentException("Vui lòng nhập lý do khám (tối đa 255 ký tự).");
        if (!Set.of("New","Confirmed","Completed","Cancelled").contains(status) && !Objects.equals(status,old.get("Status")))
            throw new IllegalArgumentException("Trạng thái lịch hẹn không hợp lệ.");
        var schedule=db.sql("""
                SELECT ScheduleID,WorkDate,DoctorID,ShiftType FROM dbo.DoctorSchedules WITH(UPDLOCK,HOLDLOCK)
                WHERE ScheduleID=TRY_CONVERT(int,:id) AND (:doc=0 OR DoctorID=:doc)
                AND ((WorkDate>=CONVERT(date,GETDATE()) AND (:edit=1 OR IsAvailable=1)) OR ScheduleID=:previous)
                """).param("id",which).param("doc",scope(user)).param("edit",id!=null?1:0).param("previous",old.get("ScheduleID"))
                    .query().listOfRows().stream().findFirst().orElseThrow(()->new IllegalArgumentException("Vui lòng chọn ca trực hợp lệ."));
        boolean same=Objects.equals(old.get("ScheduleID"),schedule.get("ScheduleID"));
        if (!SLOTS.getOrDefault(schedule.get("ShiftType"),List.of()).contains(slot) && !(same && Objects.equals(slot,old.get("TimeSlot"))))
            throw new IllegalArgumentException("Vui lòng chọn khung giờ của ca trực.");
        int patient=db.sql("SELECT PatientID FROM dbo.Patients WHERE PatientID=TRY_CONVERT(int,?)").param(form.get("PatientId"))
                      .query(Integer.class).optional().orElseThrow(()->new IllegalArgumentException("Vui lòng chọn bệnh nhân."));
        if (id==null) {
            int last=db.sql("""
                SELECT COALESCE(MAX(TRY_CONVERT(int,CASE WHEN Notes LIKE N'[[]STT: %]%' THEN
                         SUBSTRING(Notes,7,NULLIF(CHARINDEX(']',Notes),0)-7) END)),0) FROM dbo.Appointments WHERE ScheduleID=?
                """).param(schedule.get("ScheduleID")).query(Integer.class).single();
            int count=db.sql("SELECT COUNT(*) FROM dbo.Appointments WHERE ScheduleID=?").param(schedule.get("ScheduleID")).query(Integer.class).single();
            notes="[STT: "+(Math.max(count,last)+1)+"] "+notes;
        }
        if (notes.length()>255) throw new IllegalArgumentException("Ghi chú cùng số thứ tự không được vượt quá 255 ký tự.");
        var sql=id==null?"""
            INSERT dbo.Appointments(PatientID,ScheduleID,DoctorID,AppDate,TimeSlot,Reason,Status,CreatedDate,Notes)
            VALUES(:patient,:schedule,:doc,:day,:slot,:reason,:status,GETDATE(),:notes)
            """:"""
            UPDATE dbo.Appointments SET PatientID=:patient,ScheduleID=:schedule,DoctorID=:doc,AppDate=:day,
                   TimeSlot=:slot,Reason=:reason,Status=:status,Notes=:notes WHERE AppID=:id
            """;
        var q=db.sql(sql).param("patient",patient).param("schedule",schedule.get("ScheduleID")).param("doc",schedule.get("DoctorID"))
                .param("day",schedule.get("WorkDate")).param("slot",slot).param("reason",reason).param("status",status).param("notes",notes);
        if(id!=null) q=q.param("id",id);
        q.update();
    }

    @Transactional
    public void delete(int id,HospitalPrincipal user) {
        lock(id,user);
        db.sql("DELETE dbo.Appointments WHERE AppID=?").param(id).update();
    }
}
