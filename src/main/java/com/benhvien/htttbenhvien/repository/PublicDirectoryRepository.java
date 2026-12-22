package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PublicDirectoryRepository {
    private final JdbcClient db;

    private static final String DOCTORS = """
            e.EmpID,e.FullName,e.AvatarUrl,e.Specialty,e.JobTitle,e.Phone,e.Email,d.DeptName
            FROM dbo.Employees e LEFT JOIN dbo.Departments d ON d.DeptID=e.DeptID
            """;
    private static final String DEPARTMENTS = """
            SELECT d.DeptID,d.DeptName,d.Location,t.DeptTypeName FROM dbo.Departments d
            LEFT JOIN dbo.DeptTypes t ON t.DeptTypeID=d.DeptTypeID
            """;

    public record Doctor(int EmpID, String FullName, String AvatarUrl, String Specialty,
                         String JobTitle, String Phone, String Email, String DeptName) {}

    public List<NewsPreview> latestNews() {
        return db.sql("""
                SELECT TOP (3) Title, Slug, Category, CONVERT(varchar(10),PublishDate,103) AS dateShort
                FROM dbo.Articles WHERE Status='Published' ORDER BY PublishDate DESC, ArticleID ASC
                """).query((rs,i) -> new NewsPreview(rs.getString("Title"), rs.getString("Slug"),
                        rs.getString("Category"), rs.getString("dateShort"), null)).list();
    }

    public HospitalOverview overview() {
        return db.sql("""
                SELECT (SELECT COUNT(*) FROM dbo.Employees WHERE JobTitle LIKE N'%Bác sĩ%') AS doctors,
                       (SELECT COUNT(*) FROM dbo.Departments d JOIN dbo.DeptTypes t ON t.DeptTypeID=d.DeptTypeID
                        WHERE TRIM(t.DeptTypeName) IN (N'Lâm sàng',N'Cận lâm sàng',N'Cấp cứu')) AS departments,
                       (SELECT COUNT(*) FROM dbo.MedicalServices) AS services
                """).query(HospitalOverview.class).single();
    }

    public List<Doctor> doctors(boolean featured) {
        String sql = (featured ? "SELECT TOP (6) " : "SELECT ") + DOCTORS + " WHERE e.JobTitle LIKE N'%Bác sĩ%' ORDER BY "
                + (featured ? "e.FullName,e.EmpID" : "d.DeptName,e.FullName,e.EmpID");
        return db.sql(sql).query(Doctor.class).list();
    }

    public Optional<Doctor> doctor(int id) {
        return db.sql("SELECT " + DOCTORS + " WHERE e.EmpID=:id AND e.JobTitle LIKE N'%Bác sĩ%'")
                .param("id",id).query(Doctor.class).optional();
    }

    public List<Specialty> featuredDepartments() {
        return db.sql("""
                SELECT TOP (8) d.DeptID,d.DeptName,d.Location,t.DeptTypeName FROM dbo.Departments d
                JOIN dbo.DeptTypes t ON t.DeptTypeID=d.DeptTypeID WHERE t.DeptTypeName=N'Lâm sàng' ORDER BY d.DeptName
                """).query((rs,i) -> specialty(rs)).list();
    }

    private Specialty specialty(ResultSet rs) throws SQLException {
        return new Specialty(rs.getInt("DeptID"),rs.getString("DeptName"),rs.getString("Location"),
                rs.getString("DeptTypeName"),null);
    }

    public List<Specialty> departments(String type) {
        return db.sql(DEPARTMENTS + " WHERE TRIM(t.DeptTypeName)=:type ORDER BY d.DeptName")
                .param("type",type).query((rs,i) -> specialty(rs)).list();
    }

    public Optional<Specialty> department(int id) {
        return db.sql(DEPARTMENTS+" WHERE d.DeptID=:id").param("id",id).query((rs,i) -> specialty(rs)).optional();
    }

    public List<Specialist> specialists(int key) {
        return db.sql("""
                SELECT CASE WHEN e.JobTitle LIKE N'%Bác sĩ%' THEN e.EmpID END AS doctorId,
                       e.FullName,e.JobTitle,e.Specialty FROM dbo.Employees e WHERE DeptID=:id AND
                (JobTitle LIKE N'%Bác sĩ%' OR JobTitle LIKE N'%Dược%' OR JobTitle LIKE N'%Kỹ thuật%') ORDER BY FullName
                """).param("id",key).query(Specialist.class).list();
    }

    public List<ServicePrice> prices(boolean lab, boolean imaging) {
        String filter=lab ? " WHERE ServiceName LIKE N'%Xét nghiệm%'" : imaging ? """
                 WHERE ServiceName LIKE N'%Siêu âm%' OR ServiceName LIKE N'%X-Quang%' OR ServiceName LIKE N'%Chụp CT%'
                 OR ServiceName LIKE N'%Chụp MRI%' OR ServiceName LIKE N'%Nội soi%' OR ServiceName LIKE N'%Điện Tâm%' OR ServiceName LIKE N'%Điện Não%'
                """ : "";
        return db.sql("SELECT ServiceName,Description,BasePrice FROM dbo.MedicalServices "+filter+" ORDER BY ServiceName").query(ServicePrice.class).list();
    }
}
