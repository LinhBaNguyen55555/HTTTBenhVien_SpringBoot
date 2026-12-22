package com.benhvien.htttbenhvien.dto.response;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

public record ProfileOverview(PatientProfile patient, List<Visit> appointments, Set<String> pendingStatuses,
                              long visitCount, long prescriptionCount) {
    public record Visit(LocalDateTime appDate, String timeSlot, Doctor doctor, String reason, String status) {}
    public record Doctor(String fullName, String specialty) {}
}
