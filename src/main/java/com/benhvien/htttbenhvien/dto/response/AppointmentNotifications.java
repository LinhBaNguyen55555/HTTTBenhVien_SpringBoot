package com.benhvien.htttbenhvien.dto.response;

import java.util.List;

public record AppointmentNotifications(boolean success, List<Notice> data) {
    public record Notice(Integer appointmentId, Integer patientId, String patientName, String date,
                         String time, String doctorName, String status) {}
}
