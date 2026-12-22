package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LabResultAccess {
    private final JdbcClient db;

    public LabResultAccess(JdbcClient db) {
        this.db = db;
    }

    // Mirror the record directory, clinical workspaces and patient family profile.
    // A private file is served only while a result still references its exact URL.
    public void requireRead(HospitalPrincipal user, String filename) {
        if (user == null || user.role() == null || !LabImageStorage.validName(filename)) throw missing();
        Integer id = user.role() == Workspace.PATIENT ? user.patientId() : user.employeeId();
        if (id == null) throw missing();
        String url = "/lab-results/" + filename;
        var matches = db.sql("""
                SELECT rs.ResultImages, rs.Status, rs.DoctorID AS OrderingDoctor,
                       r.DoctorID AS AttendingDoctor, r.IsEmergency, r.PatientID, p.CreatedByPatientId
                FROM dbo.RecordServices rs
                JOIN dbo.MedicalRecords r ON r.RecordID = rs.RecordID
                JOIN dbo.Patients p ON p.PatientID = r.PatientID
                WHERE CHARINDEX(?, rs.ResultImages) > 0
                """).param(url).query((rs, row) -> {
            if (!ResultImageLinks.read(rs.getString("ResultImages")).contains(url)) return false;
            return switch (user.role()) {
                case LAB, ADMIN -> true;
                case EMERGENCY -> rs.getBoolean("IsEmergency");
                case DOCTOR -> Objects.equals(id, rs.getObject("OrderingDoctor"))
                        || Objects.equals(id, rs.getObject("AttendingDoctor"));
                case PATIENT -> released(rs.getString("Status"))
                        && (Objects.equals(id, rs.getObject("PatientID"))
                            || Objects.equals(id, rs.getObject("CreatedByPatientId")));
                default -> false;
            };
        }).list();
        if (!matches.contains(true)) throw missing();
    }

    static boolean released(String status) {
        return "Đã có kết quả".equals(RecordServiceDirectory.state(status)) || "DaThucHien".equals(status);
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
