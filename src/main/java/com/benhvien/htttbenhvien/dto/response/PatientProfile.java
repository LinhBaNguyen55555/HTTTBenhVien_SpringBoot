package com.benhvien.htttbenhvien.dto.response;

import java.time.LocalDate;

public record PatientProfile(Integer patientId, String fullName, LocalDate dateOfBirth, Boolean gender,
                             String address, String phone, String bhytCode, String avatarUrl, String patientCode,
                             String email, String citizenId, String personalMedicalHistory, String occupation,
                             String workplaceOrSchool) {
    public record Member(Integer patientId, String fullName) {}
    @Override public String toString() { return "PatientProfile[redacted]"; }
}
