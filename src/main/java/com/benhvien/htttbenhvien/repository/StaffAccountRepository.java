package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.StaffAccountRow;
import com.benhvien.htttbenhvien.dto.response.StaffOption;
import com.benhvien.htttbenhvien.dto.response.StaffProfile;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class StaffAccountRepository {
    private final JdbcClient db;

    public List<StaffProfile> profile(int accountId, Integer employeeId) {
        return db.sql("""
                SELECT e.FullName,e.Email,e.Phone,e.Gender,e.AvatarUrl,a.RoleName,d.DeptName
                FROM dbo.Accounts a JOIN dbo.Employees e ON e.EmpID=a.EmpID
                LEFT JOIN dbo.Departments d ON d.DeptID=e.DeptID WHERE a.AccountID=? AND e.EmpID=?
                """).param(accountId).param(employeeId).query(StaffProfile.class).list();
    }

    public Optional<String> lockPassword(int accountId, Integer employeeId) {
        return db.sql("SELECT Password FROM dbo.Accounts WITH (UPDLOCK,HOLDLOCK) WHERE AccountID=? AND EmpID=?")
                .param(accountId).param(employeeId).query(String.class).optional();
    }

    public int updateProfile(String name, String phone, String email, Boolean gender, String image, Integer employeeId) {
        return db.sql("UPDATE dbo.Employees SET FullName=?,Phone=?,Email=?,Gender=?,AvatarUrl=COALESCE(?,AvatarUrl) WHERE EmpID=?")
                .param(name).param(phone).param(email).param(gender).param(image).param(employeeId).update();
    }

    public int changePassword(int accountId, String passwordHash) {
        return db.sql("UPDATE dbo.Accounts SET Password=? WHERE AccountID=?").param(passwordHash)
                    .param(accountId).update();
    }

    public List<StaffAccountRow> search(String searchString, String roleFilter) {
        return db.sql("""
            SELECT a.AccountID,a.Username,a.RoleName,a.IsActive,e.FullName,e.JobTitle,d.DeptName
            FROM dbo.Accounts a LEFT JOIN dbo.Employees e ON e.EmpID=a.EmpID LEFT JOIN dbo.Departments d ON d.DeptID=e.DeptID
            WHERE (:q='' OR CHARINDEX(:q,a.Username)>0 OR CHARINDEX(:q,e.FullName)>0) AND (:role='' OR a.RoleName=:role)
            ORDER BY a.AccountID DESC
            """).param("q",searchString).param("role",roleFilter).query(StaffAccountRow.class).list();
    }

    public Optional<Boolean> toggle(int account) {
        return db.sql("UPDATE dbo.Accounts SET IsActive=CASE WHEN COALESCE(IsActive,1)=1 THEN 0 ELSE 1 END OUTPUT inserted.IsActive WHERE AccountID=?")
                .param(account).query(Boolean.class).optional();
    }

    public List<StaffOption> employeeOptions(Integer id) {
        return db.sql("""
                SELECT e.EmpID, CONCAT(e.FullName, ' - ', COALESCE(e.JobTitle, 'N/A')) AS label
                FROM dbo.Employees e
                WHERE ? > 0 OR NOT EXISTS (SELECT 1 FROM dbo.Accounts a WHERE a.EmpID=e.EmpID)
                ORDER BY e.FullName, e.EmpID
                """).param(id == null ? 0 : id).query(StaffOption.class).list();
    }

    public List<StaffAccountRow.Edit> edit(int id) {
        return db.sql("SELECT EmpID, Username, RoleName, IsActive FROM dbo.Accounts WHERE AccountID=?")
                .param(id).query(StaffAccountRow.Edit.class).list();
    }

    public int lockAccount(int id) {
        return db.sql("SELECT COUNT(*) FROM dbo.Accounts WITH (UPDLOCK,HOLDLOCK) WHERE AccountID=?")
                .param(id).query(Integer.class).single();
    }

    public int employeeCount(int employee) {
        return db.sql("SELECT COUNT(*) FROM dbo.Employees WITH (HOLDLOCK) WHERE EmpID=?")
                .param(employee).query(Integer.class).single();
    }

    public int usernameCount(String username, int excluded) {
        return db.sql("SELECT COUNT(*) FROM dbo.Accounts WITH (UPDLOCK,HOLDLOCK) WHERE Username=? AND AccountID<>?")
                    .param(username).param(excluded).query(Integer.class).single();
    }

    public int employeeAccountCount(int employee, int excluded) {
        return db.sql("SELECT COUNT(*) FROM dbo.Accounts WITH (UPDLOCK,HOLDLOCK) WHERE EmpID=? AND AccountID<>?")
                    .param(employee).param(excluded).query(Integer.class).single();
    }

    public int insert(int employee, String username, String role, boolean active, String passwordHash) {
        return db.sql("INSERT dbo.Accounts(EmpID,Username,RoleName,IsActive,Password) VALUES(?,?,?,?,?)")
                    .param(employee).param(username).param(role).param(active)
                    .param(passwordHash).update();
    }

    public int update(int id, int employee, String username, String role, boolean active) {
        return db.sql("UPDATE dbo.Accounts SET EmpID=?,Username=?,RoleName=?,IsActive=? WHERE AccountID=?")
                    .param(employee).param(username).param(role).param(active).param(id).update();
    }

    public List<StaffAccountRow.Summary> summary(int id) {
        return db.sql("""
                SELECT a.AccountID, a.Username, a.RoleName, a.IsActive, e.FullName
                FROM dbo.Accounts a LEFT JOIN dbo.Employees e ON e.EmpID = a.EmpID
                WHERE a.AccountID = ?
                """).param(id).query(StaffAccountRow.Summary.class).list();
    }

    public int delete(int id) {
        return db.sql("DELETE FROM dbo.Accounts WHERE AccountID = ?").param(id).update();
    }
}
