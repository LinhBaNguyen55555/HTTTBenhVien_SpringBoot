package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record AdminDashboard(int period, String todayLabel, Stats stats, List<Appointment> recentAppointments,
                             List<Patient> recentPatients, List<Invoice> recentInvoices,
                             Chart<Integer> appointments, Chart<Integer> statuses,
                             Chart<BigDecimal> payments, Chart<Integer> departments) {
    public record Stats(int totalPatients, int totalEmployees, int todayAppointments, String monthlyRevenue,
                        int lowStockMedicine, int outOfStock, int pendingToday) {}
    public record Appointment(String fullName, String initial, String phone, String date, String status) {
        @Override public String toString() { return "Appointment[redacted]"; }
    }
    public record Patient(int patientId, String fullName, String phone) {
        @Override public String toString() { return "Patient[redacted]"; }
    }
    public record Invoice(String fullName, String total, String status) {
        @Override public String toString() { return "Invoice[redacted]"; }
    }
    public record Chart<T extends Number>(List<String> labels, List<T> data) {}
    @Override public String toString() { return "AdminDashboard[redacted]"; }
}
