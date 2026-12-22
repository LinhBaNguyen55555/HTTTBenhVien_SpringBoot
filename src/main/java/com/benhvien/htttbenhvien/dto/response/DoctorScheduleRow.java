package com.benhvien.htttbenhvien.dto.response;

public record DoctorScheduleRow(int ScheduleID, int DoctorID, String WorkDate, String date,
                                String ShiftType, Boolean IsAvailable, Integer MaxAppointments,
                                String Notes, String FullName, String Specialty, boolean ended, int booked) {
    public int getScheduleId() { return ScheduleID; }
    public int getDoctorId() { return DoctorID; }
    @Override public String toString() { return "DoctorScheduleRow[redacted]"; }
}
