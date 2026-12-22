package com.benhvien.htttbenhvien.repository;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class LoginRepository {
    private final JdbcClient db;

    private static final String STAFF = """
            SELECT TOP (2) a.AccountID, a.EmpID, e.FullName, a.RoleName, a.Password, a.IsActive
            FROM dbo.Accounts a JOIN dbo.Employees e ON e.EmpID = a.EmpID
            WHERE a.Username = :login
            """;
    private static final String PATIENT = """
            SELECT a.AccId, a.PatientId, p.FullName, a.Password, a.IsActive
            FROM dbo.PatientAccounts a JOIN dbo.Patients p ON p.PatientID = a.PatientId
            WHERE a.PhoneNumber = :login
            """;

    // Dữ liệu xác thực nội bộ, không đưa vào Model hoặc principal.
    public record LoginRow(int accountId, int personId, String fullName, String roleName,
                           String password, boolean active) {
        @Override public String toString() { return "LoginRow[redacted]"; }
    }

    public List<LoginRow> find(String login, boolean patient) {
        return db.sql(patient ? PATIENT : STAFF).param("login", login)
                .query((rs, i) -> new LoginRow(rs.getInt(1), rs.getInt(2), rs.getString("FullName"),
                        patient ? null : rs.getString("RoleName"), rs.getString("Password"),
                        rs.getBoolean("IsActive"))).list();
    }
}
