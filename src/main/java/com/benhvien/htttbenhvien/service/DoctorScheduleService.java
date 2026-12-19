package com.benhvien.htttbenhvien.service;

import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DoctorScheduleService {
    private final JdbcClient db;
    // Half-hour slots finish at 11:30, 17:30 and 21:00 respectively.
    static final String ENDED = """
            (s.WorkDate < CONVERT(date,GETDATE()) OR
             (s.WorkDate = CONVERT(date,GETDATE()) AND CONVERT(time,GETDATE()) >=
               CASE s.ShiftType WHEN N'Sáng' THEN '11:30' WHEN N'Chiều' THEN '17:30'
                    WHEN N'Tối' THEN '21:00' ELSE '23:59:59' END))
            """;
    static final String BOOKED = """
            (SELECT COUNT(*) FROM dbo.Appointments ap WHERE ap.ScheduleID=s.ScheduleID
             AND (ap.Status IS NULL OR ap.Status NOT IN ('Cancelled','Canceled','Huy','DaHuy',N'Đã hủy')))
            """;
    private static final String SELECT="""
        SELECT s.ScheduleID,s.DoctorID,CONVERT(char(10),s.WorkDate,23) WorkDate,
               CONVERT(char(10),s.WorkDate,103) date,s.ShiftType,s.IsAvailable,s.MaxAppointments,s.Notes,e.FullName,e.Specialty,
                   CAST(CASE WHEN %s THEN 1 ELSE 0 END AS bit) ended, %s booked
        FROM dbo.DoctorSchedules s JOIN dbo.Employees e ON e.EmpID=s.DoctorID
        """.formatted(ENDED, BOOKED);
    private static final String DOCTOR="""
        (e.JobTitle LIKE N'%Bác sĩ%' OR e.JobTitle LIKE '%Doctor%' OR EXISTS
         (SELECT 1 FROM dbo.Accounts a WHERE a.EmpID=e.EmpID AND a.RoleName IN (N'Bác sĩ','BacSi','Doctor')))
        """;

    public DoctorScheduleService(JdbcClient db) {this.db=db;}

    public List<Map<String,Object>> doctors() {
        return db.sql("SELECT e.EmpID,CONCAT(e.FullName,' (',COALESCE(e.Specialty,'N/A'),')') label FROM dbo.Employees e WHERE "
                +DOCTOR+" ORDER BY e.FullName").query().listOfRows();
    }

    public List<Map<String,Object>> list(LocalDate date,Integer doctor) {
        return db.sql(SELECT+"""
                WHERE (:date IS NULL OR s.WorkDate=:date) AND (:doctor IS NULL OR s.DoctorID=:doctor)
                ORDER BY s.WorkDate DESC,s.ScheduleID
                """).param("date",date).param("doctor",doctor).query().listOfRows();
    }

    public List<Map<String,Object>> personal(int doctor) {
        return db.sql(SELECT+" WHERE s.DoctorID=? AND s.WorkDate>=CONVERT(date,GETDATE()) ORDER BY s.WorkDate,s.ShiftType")
                 .param(doctor).query().listOfRows();
    }

    public Map<String,Object> get(int id) {
        return db.sql(SELECT+" WHERE s.ScheduleID=?").param(id).query().listOfRows().stream().findFirst().orElseThrow(DoctorVisitService::missing);
    }

    @Transactional
    public void save(Integer id,Map<String,String> form) {
        int doctor,capacity;
        LocalDate date;
        try {
            doctor=Integer.parseInt(form.get("DoctorId"));
            capacity=Integer.parseInt(form.get("MaxAppointments"));
            date=LocalDate.parse(form.getOrDefault("WorkDate",""));
        } catch (NumberFormatException|java.time.format.DateTimeParseException ex) {
            throw new IllegalArgumentException("Vui lòng kiểm tra bác sĩ, ngày làm việc và giới hạn số ca khám.");
        }
        String shift=form.getOrDefault("ShiftType",""),notes=form.get("Notes");
        if (!Set.of("Sáng","Chiều","Tối").contains(shift) || capacity<1 || (notes!=null && notes.length()>255))
            throw new IllegalArgumentException("Vui lòng kiểm tra ca trực, giới hạn số ca khám và ghi chú.");
        if (db.sql("SELECT COUNT(*) FROM dbo.Employees e WHERE e.EmpID=? AND "+DOCTOR).param(doctor).query(Integer.class).single()==0)
            throw new IllegalArgumentException("Vui lòng chọn bác sĩ trong danh sách.");
        if (id!=null && db.sql("SELECT ScheduleID FROM dbo.DoctorSchedules WITH(UPDLOCK,HOLDLOCK) WHERE ScheduleID=?")
                           .param(id).query(Integer.class).list().isEmpty()) throw DoctorVisitService.missing();
        var conflicts=db.sql("SELECT ScheduleID FROM dbo.DoctorSchedules WITH(UPDLOCK,HOLDLOCK) WHERE DoctorID=? AND WorkDate=? AND ShiftType=?")
                        .param(doctor).param(date).param(shift).query(Integer.class).list();
        if (conflicts.stream().anyMatch(other->!other.equals(id)))
            throw new IllegalArgumentException("Bác sĩ này đã có lịch làm việc trong ca và ngày được chọn.");
        String sql=id==null ? """
            INSERT dbo.DoctorSchedules(DoctorID,WorkDate,ShiftType,MaxAppointments,IsAvailable,Notes)
            VALUES(:doctor,:date,:shift,:capacity,:open,:notes)
            """ : """
            UPDATE dbo.DoctorSchedules SET DoctorID=:doctor,WorkDate=:date,ShiftType=:shift,MaxAppointments=:capacity,
                                          IsAvailable=:open,Notes=:notes WHERE ScheduleID=:id
            """;
        var update=db.sql(sql).param("doctor",doctor).param("date",date).param("shift",shift).param("capacity",capacity)
                     .param("open",Boolean.parseBoolean(form.get("IsAvailable"))).param("notes",notes);
        if(id!=null) update=update.param("id",id);
        update.update();
    }

    @Transactional
    public void delete(int id) {
        db.sql("DELETE dbo.DoctorSchedules WHERE ScheduleID=?").param(id).update();
    }
}
