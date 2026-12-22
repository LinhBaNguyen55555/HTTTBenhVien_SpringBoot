package com.benhvien.htttbenhvien.dto.response;

import java.sql.Timestamp;

public record AppointmentDetails(Integer AppId, Integer PatientId, Integer ScheduleId, Integer DoctorID,
                                 String patientName, String Phone, Boolean Gender, String doctorName,
                                 String Specialty, String AvatarUrl, String created, String date,
                                 String TimeSlot, String Reason, String Status, String Notes, Timestamp CreatedDate) {
    // Các liên kết và trường ẩn hiện dùng cả ID và Id.
    public Integer getAppID() { return AppId; }
    public Integer getPatientID() { return PatientId; }
    @Override public String toString() { return "AppointmentDetails[redacted]"; }
}
