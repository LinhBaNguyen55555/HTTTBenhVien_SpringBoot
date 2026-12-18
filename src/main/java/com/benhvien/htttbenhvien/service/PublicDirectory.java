package com.benhvien.htttbenhvien.service;

import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PublicDirectory {
    private static final String DOCTORS = """
            e.EmpID,e.FullName,e.AvatarUrl,e.Specialty,e.JobTitle,e.Phone,e.Email,d.DeptName
            FROM dbo.Employees e LEFT JOIN dbo.Departments d ON d.DeptID=e.DeptID
            """;
    private final JdbcClient db;
    public PublicDirectory(JdbcClient db) { this.db = db; }

    public List<Map<String,Object>> latestNews() {
        return db.sql("""
                SELECT TOP (3) Title, Slug, Category, CONVERT(varchar(10),PublishDate,103) AS dateShort
                FROM dbo.Articles WHERE Status='Published' ORDER BY PublishDate DESC, ArticleID ASC
                """).query().listOfRows();
    }

    public Map<String,Object> overview() {
        return db.sql("""
                SELECT (SELECT COUNT(*) FROM dbo.Employees WHERE JobTitle LIKE N'%Bác sĩ%') AS doctors,
                       (SELECT COUNT(*) FROM dbo.Departments d JOIN dbo.DeptTypes t ON t.DeptTypeID=d.DeptTypeID
                        WHERE TRIM(t.DeptTypeName) IN (N'Lâm sàng',N'Cận lâm sàng',N'Cấp cứu')) AS departments,
                       (SELECT COUNT(*) FROM dbo.MedicalServices) AS services
                """).query().singleRow();
    }

    public List<Map<String,Object>> doctors(boolean featured) {
        String sql = (featured ? "SELECT TOP (6) " : "SELECT ") + DOCTORS + " WHERE e.JobTitle LIKE N'%Bác sĩ%' ORDER BY "
                + (featured ? "e.FullName,e.EmpID" : "d.DeptName,e.FullName,e.EmpID");
        return db.sql(sql).query().listOfRows().stream().map(PublicDirectory::withAvatar).toList();
    }

    public Map<String,Object> doctor(int id) {
        var rows = db.sql("SELECT " + DOCTORS + " WHERE e.EmpID=:id AND e.JobTitle LIKE N'%Bác sĩ%'")
                .param("id",id).query().listOfRows();
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return withAvatar(rows.getFirst());
    }

    static Map<String,Object> withAvatar(Map<String,Object> row) {
        var result = new LinkedHashMap<>(row);
        String name = (String)row.get("AvatarUrl");
        String fullName = java.util.Objects.toString(row.get("FullName"), "").strip();
        String[] words = fullName.split("\\s+");
        String initials = fullName.isEmpty() ? "D" : words[0].substring(0,1);
        if (words.length > 1) initials += words[words.length-1].substring(0,1);
        result.put("initials", initials.toUpperCase(java.util.Locale.ROOT));
        String path = null;
        if (name != null && !name.isBlank()) {
            if (name.startsWith("https://") || name.startsWith("http://")) path = name;
            else if (!name.contains("/") && !name.contains("\\") && !name.contains(":"))
                path = "/assets/img/imagedoctor/" + name;
        }
        result.put("avatar",path);
        return result;
    }
}
