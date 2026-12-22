package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.DoctorScheduleRow;
import com.benhvien.htttbenhvien.dto.response.StaffOption;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class DoctorScheduleRepository {
    private final JdbcClient db;

    private static final String SELECT="""
        SELECT s.ScheduleID,s.DoctorID,CONVERT(char(10),s.WorkDate,23) WorkDate,
               CONVERT(char(10),s.WorkDate,103) date,s.ShiftType,s.IsAvailable,s.MaxAppointments,s.Notes,e.FullName,e.Specialty,
                   CAST(CASE WHEN %s THEN 1 ELSE 0 END AS bit) ended, %s booked
        FROM dbo.DoctorSchedules s JOIN dbo.Employees e ON e.EmpID=s.DoctorID
        """.formatted(ScheduleSql.ENDED, ScheduleSql.BOOKED);
    private static final String DOCTOR="""
        (e.JobTitle LIKE N'%Bác sĩ%' OR e.JobTitle LIKE '%Doctor%' OR EXISTS
         (SELECT 1 FROM dbo.Accounts a WHERE a.EmpID=e.EmpID AND a.RoleName IN (N'Bác sĩ','BacSi','Doctor')))
        """;

    public List<StaffOption> doctors() {
        return db.sql("SELECT e.EmpID,CONCAT(e.FullName,' (',COALESCE(e.Specialty,'N/A'),')') label FROM dbo.Employees e WHERE "
                +DOCTOR+" ORDER BY e.FullName").query(StaffOption.class).list();
    }

    public List<DoctorScheduleRow> list(LocalDate date, Integer doctor) {
        return db.sql(SELECT+"""
                WHERE (:date IS NULL OR s.WorkDate=:date) AND (:doctor IS NULL OR s.DoctorID=:doctor)
                ORDER BY s.WorkDate DESC,s.ScheduleID
                """).param("date",date).param("doctor",doctor).query(DoctorScheduleRow.class).list();
    }

    public List<DoctorScheduleRow> personal(int doctor) {
        return db.sql(SELECT+" WHERE s.DoctorID=? AND s.WorkDate>=CONVERT(date,GETDATE()) ORDER BY s.WorkDate,s.ShiftType")
                 .param(doctor).query(DoctorScheduleRow.class).list();
    }

    public List<DoctorScheduleRow> byId(int id) {
        return db.sql(SELECT+" WHERE s.ScheduleID=?").param(id).query(DoctorScheduleRow.class).list();
    }

    public Integer doctorCount(int doctor) {
        return db.sql("SELECT COUNT(*) FROM dbo.Employees e WHERE e.EmpID=? AND "+DOCTOR).param(doctor).query(Integer.class).single();
    }

    public List<Integer> lock(int id) {
        return db.sql("SELECT ScheduleID FROM dbo.DoctorSchedules WITH(UPDLOCK,HOLDLOCK) WHERE ScheduleID=?")
                           .param(id).query(Integer.class).list();
    }

    public List<Integer> conflicts(int doctor, LocalDate date, String shift) {
        return db.sql("SELECT ScheduleID FROM dbo.DoctorSchedules WITH(UPDLOCK,HOLDLOCK) WHERE DoctorID=? AND WorkDate=? AND ShiftType=?")
                        .param(doctor).param(date).param(shift).query(Integer.class).list();
    }

    public int delete(int id) {
        return db.sql("DELETE dbo.DoctorSchedules WHERE ScheduleID=?").param(id).update();
    }

    public void save(Integer id, int doctor, LocalDate date, String shift, int capacity, boolean open, String notes) {
        String sql=id==null ? """
            INSERT dbo.DoctorSchedules(DoctorID,WorkDate,ShiftType,MaxAppointments,IsAvailable,Notes)
            VALUES(:doctor,:date,:shift,:capacity,:open,:notes)
            """ : """
            UPDATE dbo.DoctorSchedules SET DoctorID=:doctor,WorkDate=:date,ShiftType=:shift,MaxAppointments=:capacity,
                                          IsAvailable=:open,Notes=:notes WHERE ScheduleID=:id
            """;
        var update=db.sql(sql).param("doctor",doctor).param("date",date).param("shift",shift).param("capacity",capacity)
                     .param("open",open).param("notes",notes);
        if(id!=null) update=update.param("id",id);
        update.update();
    }
}
