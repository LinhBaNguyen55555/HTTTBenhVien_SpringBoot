package com.benhvien.htttbenhvien.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class HospitalAuthenticationProvider implements AuthenticationProvider {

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
    private static final Pattern LEGACY_DIGEST = Pattern.compile("[A-Za-z0-9+/]{43}=");
    private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder();
    private final JdbcClient jdbc;

    public HospitalAuthenticationProvider(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Authentication authenticate(Authentication request) {
        boolean patient = "patient".equals(request.getDetails());
        if (!patient && !"staff".equals(request.getDetails())) throw invalidLogin();
        String login = request.getName().strip();
        if (login.isEmpty() || !(request.getCredentials() instanceof String password) || password.isEmpty()) {
            throw invalidLogin();
        }
        var matches = jdbc.sql(patient ? PATIENT : STAFF).param("login", login)
                .query((rs, row) -> {
                    Workspace role = patient ? Workspace.PATIENT : Workspace.fromStaffRole(rs.getString("RoleName")).orElse(null);
                    int personId = rs.getInt(2);
                    var user = new HospitalPrincipal(rs.getInt(1), patient ? null : personId,
                            patient ? personId : null, rs.getString("FullName"), role);
                    return new LoginRow(user, rs.getString("Password"), rs.getBoolean("IsActive"));
                }).list();
        if (matches.size() != 1) throw invalidLogin();
        var row = matches.getFirst();
        if (!row.active() || row.user().role() == null || !matchesPassword(password, row.password(), patient)) {
            throw invalidLogin();
        }
        var authority = new SimpleGrantedAuthority("ROLE_" + row.user().role().name());
        return UsernamePasswordAuthenticationToken.authenticated(row.user(), null, List.of(authority));
    }

    private static final String PATIENT_PREFIX = "{pbkdf2@SpringSecurity_v5_8}";
    private static final org.springframework.security.crypto.password.PasswordEncoder PATIENT_PASSWORDS =
            org.springframework.security.crypto.password.Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();

    public static String encodePatientPassword(String password) {
        return PATIENT_PREFIX + PATIENT_PASSWORDS.encode(password);
    }

    private static boolean matchesPassword(String password, String stored, boolean patient) {
        if (patient && stored.startsWith(PATIENT_PREFIX))
            return PATIENT_PASSWORDS.matches(password,stored.substring(PATIENT_PREFIX.length()));
        if (stored.startsWith("$2")) return BCRYPT.matches(password, stored);
        if (LEGACY_DIGEST.matcher(stored).matches()) {
            return equal(digest(password), stored)
                    || (!patient && equal(digest(password + "HTTTBenhVien_Salt_2024"), stored));
        }
        return equal(password, stored);
    }

    public static boolean matchesStaffPassword(String password, String stored) {
        return matchesPassword(password, stored, false);
    }

    public static String legacyStaffHash(String password) {
        return digest(password);
    }

    private static String digest(String value) {
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static boolean equal(String left, String right) {
        return MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }

    private static BadCredentialsException invalidLogin() {
        return new BadCredentialsException("Thông tin đăng nhập không hợp lệ.");
    }

    @Override
    public boolean supports(Class<?> type) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(type);
    }

    private record LoginRow(HospitalPrincipal user, String password, boolean active) {}
}
