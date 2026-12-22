package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.request.ContactRequest;
import com.benhvien.htttbenhvien.dto.request.ContactResolution;
import com.benhvien.htttbenhvien.dto.response.ContactRow;
import com.benhvien.htttbenhvien.dto.response.EmployeeOption;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ContactRepository {
    private final JdbcClient db;

    private static final String SELECT = """
            SELECT c.*,e.FullName resolvedName,FORMAT(c.SubmitDate,'dd/MM/yy HH:mm') shortDate,
            FORMAT(c.SubmitDate,'dd/MM/yyyy HH:mm') fullDate, FORMAT(c.ResolvedDate,'dd/MM/yyyy HH:mm') resolutionDate
            FROM dbo.Contacts c LEFT JOIN dbo.Employees e ON e.EmpID=c.ResolvedBy
            """;

    public void insert(ContactRequest request) {
        db.sql("""
                INSERT dbo.Contacts(FullName,Email,Phone,Subject,MessageContent,Status,SubmitDate)
                VALUES(:name,:email,:phone,:subject,:message,'New',GETDATE())
                """).param("name",request.name()).param("email",request.email()).param("phone",request.phone()).param("subject",request.subject()).param("message",request.message()).update();
    }

    public List<ContactRow> list(String searchString,String statusFilter) {
        return db.sql(SELECT+"""
                WHERE (:search='' OR CHARINDEX(:search,c.FullName)>0 OR CHARINDEX(:search,c.Subject)>0 OR
                CHARINDEX(:search,c.Email)>0 OR CHARINDEX(:search,c.Phone)>0) AND (:status='' OR c.Status=:status)
                ORDER BY c.SubmitDate DESC,c.ContactID DESC
                """).param("search",searchString).param("status",statusFilter).query(ContactRow.class).list();
    }

    public Optional<ContactRow> find(int id) {
        return db.sql(SELECT+" WHERE c.ContactID=?").param(id).query(ContactRow.class).optional();
    }

    public List<EmployeeOption> employees() {
        return db.sql("SELECT EmpID,FullName FROM dbo.Employees ORDER BY FullName").query(EmployeeOption.class).list();
    }

    public boolean employeeExists(int employee) {
        return db.sql("SELECT COUNT(*) FROM dbo.Employees WHERE EmpID=?").param(employee).query(Integer.class).single()>0;
    }

    public int resolve(ContactResolution request) {
        return db.sql("""
                UPDATE dbo.Contacts SET Status=:status,ResolvedBy=:employee,ResolveNote=:note,
                ResolvedDate=CASE WHEN :status='DaXuLy' THEN COALESCE(ResolvedDate,GETDATE()) ELSE ResolvedDate END WHERE ContactID=:id
                """).param("status",request.status()).param("employee",request.employee(),java.sql.Types.INTEGER).param("note",request.note(),java.sql.Types.NVARCHAR).param("id",request.id()).update();
    }

    public boolean delete(int id) {
        return db.sql("DELETE FROM dbo.Contacts WHERE ContactID=?").param(id).update()>0;
    }
}
