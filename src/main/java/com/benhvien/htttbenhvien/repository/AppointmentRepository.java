package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.AppointmentDetails;
import com.benhvien.htttbenhvien.dto.response.AppointmentOptions;
import java.sql.Date;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AppointmentRepository {
    private final JdbcClient db;

    private static final String SELECT="""
            SELECT a.*,p.FullName patientName,p.Phone,p.Gender,e.FullName doctorName,e.Specialty,e.AvatarUrl,
                   FORMAT(a.CreatedDate,'dd/MM/yyyy HH:mm') created,CONVERT(char(10),a.AppDate,103) date
            FROM dbo.Appointments a LEFT JOIN dbo.Patients p ON p.PatientID=a.PatientID
            LEFT JOIN dbo.Employees e ON e.EmpID=a.DoctorID
            """;

    public record Current(String Status, Integer ScheduleID, String TimeSlot, Integer PatientID) {}
    public record Schedule(Integer ScheduleID, Date WorkDate, Integer DoctorID, String ShiftType,
                           Boolean IsAvailable, Integer MaxAppointments, int booked) {}
    public record SlotUsage(int total, int samePatient) {}

    private static final String LOCK_SCHEDULE = """
            SELECT s.ScheduleID,s.WorkDate,s.DoctorID,s.ShiftType,s.IsAvailable,s.MaxAppointments,
                   %s booked
            FROM dbo.DoctorSchedules s WITH(UPDLOCK,HOLDLOCK)
            """.formatted(ScheduleSql.BOOKED);

    public List<AppointmentDetails> list(String search, Set<String> statuses, int doctor) {
        return db.sql(SELECT+"""
                WHERE (:doc=0 OR a.DoctorID=:doc) AND (:s='' OR CHARINDEX(:s,p.FullName)>0 OR CHARINDEX(:s,e.FullName)>0)
                AND (:allStates=1 OR a.Status IN (:states)) ORDER BY a.AppDate DESC,a.AppID DESC
                """).param("doc",doctor).param("s",search).param("allStates",statuses.isEmpty()?1:0)
                .param("states",statuses.isEmpty()?Set.of(""):statuses).query(AppointmentDetails.class).list();
    }

    public Optional<AppointmentDetails> get(int id, int doctor) {
        return db.sql(SELECT+" WHERE a.AppID=:id AND (:d=0 OR a.DoctorID=:d)").param("id",id).param("d",doctor)
                 .query(AppointmentDetails.class).optional();
    }

    public AppointmentOptions options(boolean edit, Integer selected, int doctor) {
        String available="s.IsAvailable=1 AND NOT " + ScheduleSql.ENDED
                + " AND (s.MaxAppointments IS NULL OR s.MaxAppointments > " + ScheduleSql.BOOKED + ")";
        if (edit) available = "(" + available + " OR s.ScheduleID=:selected)";
        var query=db.sql("""
                    SELECT s.ScheduleID id,CONCAT(e.FullName,' - ',CONVERT(char(10),s.WorkDate,103),N' - Ca ',s.ShiftType) label
                    FROM dbo.DoctorSchedules s JOIN dbo.Employees e ON e.EmpID=s.DoctorID WHERE (:doc=0 OR s.DoctorID=:doc) AND
                    """+available+" ORDER BY s.WorkDate "+(edit?"DESC":"ASC")+",s.ScheduleID").param("doc",doctor);
        if(edit) query=query.param("selected",selected);
        return new AppointmentOptions(db.sql("SELECT PatientID id,FullName label FROM dbo.Patients ORDER BY FullName").query(AppointmentOptions.Option.class).list(),
                      query.query(AppointmentOptions.Option.class).list());
    }

    public Optional<String> shift(int scheduleId, int doctor) {
        return db.sql("SELECT ShiftType FROM dbo.DoctorSchedules WHERE ScheduleID=:id AND (:doc=0 OR DoctorID=:doc)")
                 .param("id",scheduleId).param("doc",doctor).query(String.class).optional();
    }

    public Optional<Current> lock(int id, int doctor) {
        return db.sql("SELECT Status,ScheduleID,TimeSlot,PatientID FROM dbo.Appointments WITH(UPDLOCK,HOLDLOCK) WHERE AppID=:id AND (:doc=0 OR DoctorID=:doc)")
                 .param("id",id).param("doc",doctor).query(Current.class).optional();
    }

    public Optional<Schedule> lockSchedule(String which, int doctor) {
        return db.sql(LOCK_SCHEDULE + " WHERE s.ScheduleID=TRY_CONVERT(int,:id) AND (:doc=0 OR s.DoctorID=:doc)")
                .param("id",which).param("doc",doctor).query(Schedule.class).optional();
    }

    public List<Schedule> day(int doctor, LocalDate day) {
        return db.sql("""
                SELECT s.ScheduleID,s.WorkDate,s.DoctorID,s.ShiftType,s.IsAvailable,s.MaxAppointments,
                       %s booked
                FROM dbo.DoctorSchedules s WHERE s.DoctorID=? AND s.WorkDate=?
                """.formatted(ScheduleSql.BOOKED)).param(doctor).param(day).query(Schedule.class).list();
    }

    public Set<String> fullSlots(int doctor, LocalDate day, Set<String> cancelled) {
        return new HashSet<>(db.sql("""
                SELECT TimeSlot FROM dbo.Appointments WHERE DoctorID=:doctor
                  AND AppDate>=:day AND AppDate<:tomorrow AND (Status IS NULL OR Status NOT IN (:cancelled))
                GROUP BY TimeSlot HAVING COUNT(*)>=15
                """).param("doctor", doctor).param("day",day).param("tomorrow",day.plusDays(1))
                .param("cancelled",cancelled).query(String.class).list());
    }

    public List<Schedule> lockDay(int doctor, LocalDate day) {
        return db.sql(LOCK_SCHEDULE + " WHERE s.DoctorID=? AND s.WorkDate=? ORDER BY s.ScheduleID")
                .param(doctor).param(day).query(Schedule.class).list();
    }

    public SlotUsage lockSlot(int doctor, LocalDate day, String slot, Integer patient, Integer exclude, Set<String> cancelled) {
        return db.sql("""
                SELECT COUNT(*) total, COUNT(CASE WHEN PatientID=:patient THEN 1 END) samePatient
                FROM dbo.Appointments WITH (UPDLOCK,HOLDLOCK)
                WHERE DoctorID=:doctor AND AppDate>=:day AND AppDate<:tomorrow AND TimeSlot=:slot
                  AND AppID<>:exclude AND (Status IS NULL OR Status NOT IN (:cancelled))
                """).param("doctor",doctor).param("day",day).param("tomorrow",day.plusDays(1)).param("slot",slot)
                .param("patient",patient).param("exclude",exclude == null ? -1 : exclude)
                .param("cancelled",cancelled).query(SlotUsage.class).single();
    }

    public Optional<Integer> patient(String requestedId) {
        return db.sql("SELECT PatientID FROM dbo.Patients WHERE PatientID=TRY_CONVERT(int,?)").param(requestedId)
                      .query(Integer.class).optional();
    }

    public int lastNumber(int scheduleId) {
        return db.sql("""
                SELECT COALESCE(MAX(TRY_CONVERT(int,CASE WHEN Notes LIKE N'[[]STT: %]%' THEN
                         SUBSTRING(Notes,7,NULLIF(CHARINDEX(']',Notes),0)-7) END)),0) FROM dbo.Appointments WHERE ScheduleID=?
                """).param(scheduleId).query(Integer.class).single();
    }

    public int count(int scheduleId) {
        return db.sql("SELECT COUNT(*) FROM dbo.Appointments WHERE ScheduleID=?").param(scheduleId).query(Integer.class).single();
    }

    public void save(Integer id, int patient, Schedule schedule, String slot, String reason, String status, String notes) {
        var sql=id==null?"""
            INSERT dbo.Appointments(PatientID,ScheduleID,DoctorID,AppDate,TimeSlot,Reason,Status,CreatedDate,Notes)
            VALUES(:patient,:schedule,:doc,:day,:slot,:reason,:status,GETDATE(),:notes)
            """:"""
            UPDATE dbo.Appointments SET PatientID=:patient,ScheduleID=:schedule,DoctorID=:doc,AppDate=:day,
                   TimeSlot=:slot,Reason=:reason,Status=:status,Notes=:notes WHERE AppID=:id
            """;
        var q=db.sql(sql).param("patient",patient).param("schedule",schedule.ScheduleID()).param("doc",schedule.DoctorID())
                .param("day",schedule.WorkDate()).param("slot",slot).param("reason",reason).param("status",status).param("notes",notes);
        if(id!=null) q=q.param("id",id);
        q.update();
    }

    public void cancel(int id, String notes) {
        db.sql("UPDATE dbo.Appointments SET Status='Cancelled',Notes=COALESCE(NULLIF(?,''),Notes) WHERE AppID=?")
                .param(notes).param(id).update();
    }

    public void delete(int id) {
        db.sql("DELETE dbo.Appointments WHERE AppID=?").param(id).update();
    }
}
