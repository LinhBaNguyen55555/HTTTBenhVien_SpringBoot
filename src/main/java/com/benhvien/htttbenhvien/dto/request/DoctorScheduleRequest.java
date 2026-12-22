package com.benhvien.htttbenhvien.dto.request;

import java.util.Map;

public record DoctorScheduleRequest(String doctorId, String workDate, String shiftType,
                                    String maxAppointments, boolean available, String notes) {
    public static DoctorScheduleRequest from(Map<String,String> fields) {
        return new DoctorScheduleRequest(fields.get("DoctorId"), fields.getOrDefault("WorkDate",""),
                fields.getOrDefault("ShiftType",""), fields.get("MaxAppointments"),
                Boolean.parseBoolean(fields.get("IsAvailable")), fields.get("Notes"));
    }
    @Override public String toString() { return "DoctorScheduleRequest[redacted]"; }
}
