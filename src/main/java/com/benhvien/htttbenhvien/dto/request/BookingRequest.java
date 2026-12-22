package com.benhvien.htttbenhvien.dto.request;

import java.util.Map;

public record BookingRequest(String bookingType, String selectedRelativeId, String doctorId, String appDate,
                             String timeSlot, String scheduleId, String reason, PatientInput patient) {
    public record PatientInput(String fullName, String phone, String email, String dob, String gender,
                               String citizenId, String bhytCode, String address, String occupation,
                               String workplaceOrSchool) {
        @Override public String toString() { return "PatientInput[redacted]"; }
    }

    public static BookingRequest from(Map<String,String> form) {
        return new BookingRequest(form.getOrDefault("BookingType", "self"), form.getOrDefault("SelectedRelativeId", ""),
                form.getOrDefault("DoctorId", "0"), form.getOrDefault("AppDate", ""), form.get("TimeSlot"),
                form.getOrDefault("ScheduleId", ""), form.get("Reason"),
                new PatientInput(form.get("Patient.FullName"), form.get("Patient.Phone"), form.get("Patient.Email"),
                        form.getOrDefault("Patient.Dob", ""), form.get("Patient.Gender"), form.get("Patient.CitizenId"),
                        form.get("Patient.BhytCode"), form.get("Patient.Address"), form.get("Patient.Occupation"),
                        form.get("Patient.WorkplaceOrSchool")));
    }

    @Override public String toString() { return "BookingRequest[redacted]"; }
}
