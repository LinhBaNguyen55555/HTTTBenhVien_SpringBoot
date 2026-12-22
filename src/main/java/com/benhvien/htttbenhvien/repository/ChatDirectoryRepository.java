package com.benhvien.htttbenhvien.repository;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ChatDirectoryRepository {
    private final JdbcClient db;

    public List<String> departments() {
        return db.sql("SELECT CONCAT('- ',DeptName) FROM dbo.Departments ORDER BY DeptName").query(String.class).list();
    }
    public List<String> doctors() {
        return db.sql("SELECT CONCAT('- BS. ',FullName,N' · ',COALESCE(Specialty,N'Chung')) FROM dbo.Employees WHERE JobTitle LIKE N'%Bác sĩ%' OR JobTitle LIKE '%Doctor%' ORDER BY FullName").query(String.class).list();
    }
    public List<String> schedules(boolean todayOnly) {
        return db.sql("""
                SELECT CONCAT('- ',e.FullName,N' · ',CONVERT(varchar(10),s.WorkDate,103),N' · ',
                              COALESCE(s.ShiftType,N'Cả ngày'),N' · ',
                              CASE WHEN s.IsAvailable=1 THEN N'Sẵn sàng nhận bệnh' ELSE N'Đã kín lịch' END)
                FROM dbo.DoctorSchedules s JOIN dbo.Employees e ON e.EmpID=s.DoctorID
                WHERE s.WorkDate >= CONVERT(date,GETDATE())
                  AND (:todayOnly=0 OR s.WorkDate < DATEADD(day,1,CONVERT(date,GETDATE())))
                ORDER BY s.WorkDate,e.FullName,s.ShiftType
                """).param("todayOnly",todayOnly ? 1 : 0).query(String.class).list();
    }
}
