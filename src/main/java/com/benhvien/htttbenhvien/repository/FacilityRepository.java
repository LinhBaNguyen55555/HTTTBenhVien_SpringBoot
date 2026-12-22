package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.BedRow;
import com.benhvien.htttbenhvien.dto.response.BedStatus;
import com.benhvien.htttbenhvien.dto.response.DepartmentEmployee;
import com.benhvien.htttbenhvien.dto.response.DepartmentRoom;
import com.benhvien.htttbenhvien.dto.response.DepartmentRow;
import com.benhvien.htttbenhvien.dto.response.EmployeeRow;
import com.benhvien.htttbenhvien.dto.response.FacilityDirectory;
import com.benhvien.htttbenhvien.dto.response.RoomBed;
import com.benhvien.htttbenhvien.dto.response.RoomRow;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class FacilityRepository {
    private final JdbcClient db;

    public List<DepartmentRow> departments(String searchString, Integer deptTypeId) {
        return db.sql("""
                SELECT d.*, t.DeptTypeName DeptTypeIDLabel, CASE t.DeptTypeName WHEN N'Lâm sàng' THEN 'badge-primary'
                    WHEN N'Cận lâm sàng' THEN 'badge-success' WHEN N'Hỗ trợ' THEN 'badge-warning' ELSE 'badge-secondary' END badge,
                    (SELECT COUNT(*) FROM dbo.Employees e WHERE e.DeptID=d.DeptID) employeeCount,
                    (SELECT COUNT(*) FROM dbo.Rooms r WHERE r.DeptID=d.DeptID) roomCount FROM dbo.Departments d
                LEFT JOIN dbo.DeptTypes t ON t.DeptTypeID=d.DeptTypeID
                WHERE (:q='' OR CHARINDEX(:q,d.DeptName)>0)
                  AND (:typeId IS NULL OR d.DeptTypeID=:typeId)
                ORDER BY d.DeptID
                """).param("q",searchString).param("typeId",deptTypeId).query(DepartmentRow.class).list();
    }

    public List<DepartmentEmployee> departmentEmployees(String key) {
        return db.sql("SELECT TOP (10) FullName,JobTitle,Specialty FROM dbo.Employees WHERE DeptID=? ORDER BY EmpID").param(key).query(DepartmentEmployee.class).list();
    }

    public List<DepartmentRoom> departmentRooms(String key) {
        return db.sql("SELECT r.RoomNumber,t.RoomTypeName FROM dbo.Rooms r LEFT JOIN dbo.RoomTypes t ON t.RoomTypeID=r.RoomTypeID WHERE r.DeptID=? ORDER BY r.RoomID").param(key).query(DepartmentRoom.class).list();
    }

    public List<RoomRow> rooms(String searchString, Integer deptId, Integer roomTypeId) {
        return db.sql("""
            SELECT r.RoomID,r.RoomNumber,d.DeptName,t.RoomTypeName,
                   (SELECT COUNT(*) FROM dbo.Beds b WHERE b.RoomID=r.RoomID) bedCount,
                   (SELECT COUNT(*) FROM dbo.Beds b WHERE b.RoomID=r.RoomID AND b.IsOccupied=1) occupiedCount
            FROM dbo.Rooms r LEFT JOIN dbo.Departments d ON r.DeptID=d.DeptID LEFT JOIN dbo.RoomTypes t ON r.RoomTypeID=t.RoomTypeID
            WHERE (:q='' OR CHARINDEX(:q,r.RoomNumber)>0)
              AND (:deptId IS NULL OR r.DeptID=:deptId)
              AND (:roomTypeId IS NULL OR r.RoomTypeID=:roomTypeId)
            ORDER BY r.RoomID
            """).param("q",searchString).param("deptId",deptId).param("roomTypeId",roomTypeId).query(RoomRow.class).list();
    }

    public List<RoomBed> roomBeds(String id) {
        return db.sql("SELECT BedID,BedNumber,PricePerDay,IsOccupied FROM dbo.Beds WHERE RoomID=? ORDER BY BedNumber,BedID")
                .param(id).query(RoomBed.class).list();
    }

    public List<BedRow> beds(String searchString, Integer deptId, Integer roomId, String status) {
        return db.sql("""
            SELECT b.*,r.RoomNumber,d.DeptName
            FROM dbo.Beds b LEFT JOIN dbo.Rooms r ON b.RoomID=r.RoomID LEFT JOIN dbo.Departments d ON r.DeptID=d.DeptID
            WHERE (:q='' OR CHARINDEX(:q,b.BedNumber)>0)
              AND (:deptId IS NULL OR r.DeptID=:deptId)
              AND (:roomId IS NULL OR b.RoomID=:roomId)
              AND (:status='' OR (:status='occupied' AND COALESCE(b.IsOccupied,0)=1) OR (:status='empty' AND COALESCE(b.IsOccupied,0)=0))
            ORDER BY b.BedID
            """).param("q",searchString).param("deptId",deptId).param("roomId",roomId).param("status",status).query(BedRow.class).list();
    }

    public List<BedStatus> toggleOccupied(int bedId) {
        return db.sql("""
            UPDATE dbo.Beds SET IsOccupied = CASE WHEN COALESCE(IsOccupied,0)=1 THEN 0 ELSE 1 END
            OUTPUT inserted.BedNumber, inserted.IsOccupied
            WHERE BedID=?
            """).param(bedId).query(BedStatus.class).list();
    }

    public FacilityDirectory.BedLocation bedLocation(String id) {
        return db.sql("SELECT r.RoomNumber,d.DeptName FROM dbo.Beds b LEFT JOIN dbo.Rooms r ON b.RoomID=r.RoomID LEFT JOIN dbo.Departments d ON r.DeptID=d.DeptID WHERE b.BedID=?").param(id).query(FacilityDirectory.BedLocation.class).single();
    }

    public List<EmployeeRow> employees(String searchString) {
        return db.sql("""
            SELECT e.EmpID,e.FullName,e.AvatarUrl,e.Gender,e.AcademicTitle,e.JobTitle,e.Specialty,e.Phone,e.Email,d.DeptName,
                   COUNT(CASE WHEN e.JobTitle=N'Bác sĩ' THEN 1 END) OVER() doctorCount,
                   COUNT(CASE WHEN e.JobTitle IN (N'Y tá',N'Điều dưỡng') THEN 1 END) OVER() nurseCount
            FROM dbo.Employees e LEFT JOIN dbo.Departments d ON d.DeptID=e.DeptID
            WHERE :q='' OR CHARINDEX(:q,e.FullName)>0 OR CHARINDEX(:q,e.JobTitle)>0 ORDER BY e.EmpID
            """).param("q",searchString).query(EmployeeRow.class).list();
    }
}
