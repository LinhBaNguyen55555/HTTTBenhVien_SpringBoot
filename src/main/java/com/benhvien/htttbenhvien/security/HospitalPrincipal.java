package com.benhvien.htttbenhvien.security;

import java.io.Serializable;
import org.springframework.security.core.AuthenticatedPrincipal;

public record HospitalPrincipal(int accountId, Integer employeeId, Integer patientId,
                                String displayName, Workspace role) implements AuthenticatedPrincipal, Serializable {

    @Override
    public String getName() {
        return (role == Workspace.PATIENT ? "patient:" : "staff:") + accountId;
    }
}
