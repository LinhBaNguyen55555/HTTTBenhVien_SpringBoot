package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.security.Workspace;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import static com.benhvien.htttbenhvien.security.Workspace.*;

final class StaffNavigation {
    record Link(String controller, String label, String icon, String url) {
        Link(String controller, String label, String icon) {
            this(controller, label, icon, "/Admin/" + controller + "/Index");
        }
    }

    static Map<String, List<Link>> forRole(Workspace role) {
        var groups = new LinkedHashMap<String, List<Link>>();
        var home = new Link("Home", "Tổng quan", "th-large");
        var triage = new Link("EmergencyWorkspace", "Cấp cứu", "ambulance");
        var reception = new Link("ReceptionWorkspace", "Tiếp đón", "concierge-bell");
        var doctor = new Link("DoctorWorkspace", "Phòng khám", "stethoscope");
        var lab = new Link("LabWorkspace", "Cận lâm sàng", "microscope");
        var cashier = new Link("CashierWorkspace", "Thu ngân", "cash-register");
        var pharmacy = new Link("PharmacyWorkspace", "Cấp phát thuốc", "pills");
        var patients = new Link("Patient", role == DOCTOR ? "Bệnh nhân của tôi" : "Bệnh nhân", "user-injured");
        var appointments = new Link("Appointment", role == DOCTOR ? "Lịch khám của tôi" : "Lịch khám", "calendar-check");
        var records = new Link("MedicalRecord", "Hồ sơ bệnh án", "notes-medical");
        var orders = new Link("RecordService", "Chỉ định dịch vụ", "vial");
        var rx = new Link("Prescription", "Đơn thuốc", "prescription");
        var schedule = new Link("DoctorSchedule", "Lịch trực bác sĩ", "calendar-alt");
        var services = new Link("MedicalService", "Dịch vụ y tế", "briefcase-medical");
        var invoices = new Link("Invoice", "Hóa đơn", "file-invoice-dollar");
        var report = new Link("FinancialReport", "Báo cáo doanh thu", "chart-line");
        var medicine = new Link("Medicine", "Kho thuốc", "capsules");
        var supplies = new Link("MedicalSupply", "Vật tư y tế", "boxes");

        if (role == ADMIN || role == NURSE || role == EMERGENCY || role == RECEPTION)
            groups.put("", List.of(home));
        switch (role) {
            case ADMIN -> {
                groups.put("Bàn làm việc", List.of(reception, triage, doctor, lab, cashier, pharmacy));
                groups.put("Khám chữa bệnh", List.of(patients, appointments, records, orders, rx));
                groups.put("Nhân sự", List.of(new Link("Employee", "Nhân viên", "user-md"), schedule));
                groups.put("Cơ sở và dịch vụ", List.of(new Link("Department", "Khoa", "hospital"),
                        new Link("Room", "Phòng", "door-open"), new Link("Bed", "Giường bệnh", "bed"),
                        services, new Link("IcdDictionary", "Từ điển ICD-10", "book-medical")));
                groups.put("Dược và vật tư", List.of(medicine, supplies));
                groups.put("Tài chính", List.of(invoices, report));
                groups.put("Quản trị", List.of(new Link("Account", "Tài khoản nhân viên", "user-shield"),
                        new Link("Article", "Bài viết", "newspaper"), new Link("Contact", "Liên hệ", "envelope"),
                        new Link("WebMenu", "Menu website", "list-ul")));
            }
            case DOCTOR -> groups.put("Khám chữa bệnh", List.of(
                    new Link("DoctorWorkspace", "Khám trong ngày", "stethoscope"),
                    new Link("DoctorSchedule", "Lịch trực của tôi", "calendar-alt", "/Admin/DoctorSchedule/Personal"),
                    patients, appointments, records, orders, rx));
            case NURSE -> groups.put("Điều dưỡng", List.of(patients, appointments));
            case EMERGENCY -> groups.put("Bàn làm việc", List.of(triage));
            case RECEPTION -> groups.put("Lễ tân", List.of(reception, patients, schedule, appointments, invoices));
            case CASHIER, ACCOUNTING -> groups.put("Tài chính", List.of(cashier, report, invoices, patients));
            case LAB -> groups.put("Cận lâm sàng", List.of(lab, orders, services));
            case PHARMACY -> groups.put("Quầy dược", List.of(pharmacy, medicine, supplies, rx));
            case PATIENT -> { }
        }
        return groups;
    }
}
