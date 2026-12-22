package com.benhvien.htttbenhvien.dto.response;

import java.util.List;

public record ReceptionBoard(List<Appointment> appointments, List<WalkIn> walkins, List<Doctor> doctors,
                             int totalAppointments, long totalPending, long totalCheckedIn, long totalCancelled) {
    public record Appointment(Integer AppID, String Reason, String TimeSlot, String appDate, String FullName,
                              String Phone, String doctor, int today, int late, String state) {}
    public record WalkIn(String Notes, String Diagnosis, String Conclusion, String time, String day,
                         String FullName, String Phone, String doctor) {}
    public record Doctor(int EmpID, String FullName) {}
}
