package com.benhvien.htttbenhvien.dto.response;

public record AppointmentRow(Integer AppID, Integer PatientID, Integer DoctorID, String patientName,
                             String Phone, String doctorName, String Specialty, String avatar, String date,
                             String TimeSlot, String Reason, String Status) {
    @Override public String toString() { return "AppointmentRow[redacted]"; }
}
