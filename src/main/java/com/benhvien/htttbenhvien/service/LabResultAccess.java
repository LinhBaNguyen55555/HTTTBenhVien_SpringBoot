package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.repository.LabWorkspaceRepository;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LabResultAccess {
    private final LabWorkspaceRepository repository;

    public LabResultAccess(LabWorkspaceRepository repository) {
        this.repository = repository;
    }

    // Mirror the record directory, clinical workspaces and patient family profile.
    // A private file is served only while a result still references its exact URL.
    public void requireRead(HospitalPrincipal user, String filename) {
        if (user == null || user.role() == null || !LabImageStorage.validName(filename)) throw missing();
        Integer id = user.role() == Workspace.PATIENT ? user.patientId() : user.employeeId();
        if (id == null) throw missing();
        String url = "/lab-results/" + filename;
        boolean allowed = repository.references(url).stream().anyMatch(row -> {
            if (!ResultImageLinks.read(row.ResultImages()).contains(url)) return false;
            return switch (user.role()) {
                case LAB, ADMIN -> true;
                case EMERGENCY -> Boolean.TRUE.equals(row.IsEmergency());
                case DOCTOR -> Objects.equals(id, row.OrderingDoctor())
                        || Objects.equals(id, row.AttendingDoctor());
                case PATIENT -> released(row.Status())
                        && (Objects.equals(id, row.PatientID())
                            || Objects.equals(id, row.CreatedByPatientId()));
                default -> false;
            };
        });
        if (!allowed) throw missing();
    }

    static boolean released(String status) {
        return "Đã có kết quả".equals(RecordServiceDirectory.state(status)) || "DaThucHien".equals(status);
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
