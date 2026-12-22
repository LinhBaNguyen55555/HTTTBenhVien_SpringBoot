package com.benhvien.htttbenhvien.dto.request;

import java.util.Map;

public record AppointmentRequest(String patientId, String scheduleId, String timeSlot, String status,
                                 String reason, String notes) {
    public static AppointmentRequest from(Map<String,String> form) {
        return new AppointmentRequest(form.get("PatientId"), form.getOrDefault("ScheduleId",""),
                form.getOrDefault("TimeSlot",""), form.getOrDefault("Status","New"),
                form.getOrDefault("Reason","").strip(), form.getOrDefault("Notes","").strip());
    }

    @Override public String toString() { return "AppointmentRequest[redacted]"; }
}
