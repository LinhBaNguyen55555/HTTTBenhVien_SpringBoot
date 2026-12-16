package com.benhvien.htttbenhvien.security;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public enum Workspace {
    ADMIN("quan-tri", "Quản trị", "Admin"),
    DOCTOR("bac-si", "Bác sĩ", "Bác sĩ", "BacSi", "Doctor"),
    NURSE("dieu-duong", "Điều dưỡng", "Nurse", "Y tá", "Điều dưỡng"),
    RECEPTION("le-tan", "Lễ tân", "Lễ tân", "LeTan", "Receptionist"),
    LAB("can-lam-sang", "Cận lâm sàng", "Cận lâm sàng", "CanLamSang", "Kỹ thuật", "KyThuat", "Technician"),
    PHARMACY("duoc", "Quầy dược", "Dược sĩ", "DuocSi", "Pharmacist"),
    CASHIER("thu-ngan", "Thu ngân", "Thu ngân", "ThuNgan", "Cashier"),
    ACCOUNTING("ke-toan", "Kế toán", "Kế toán", "KeToan", "Accountant"),
    EMERGENCY("cap-cuu", "Cấp cứu", "Cấp cứu", "CapCuu", "Emergency"),
    PATIENT("benh-nhan", "Bệnh nhân");

    private final String slug;
    private final String label;
    private final List<String> staffAliases;

    Workspace(String slug, String label, String... staffAliases) {
        this.slug = slug;
        this.label = label;
        this.staffAliases = List.of(staffAliases);
    }

    public String getPath() { return "/workspace/" + slug; }
    public String landingPage() {
        return switch (this) {
            case ADMIN, NURSE -> "/Admin/Home/Index";
            case DOCTOR -> "/Admin/DoctorWorkspace/Index";
            case RECEPTION -> "/Admin/ReceptionWorkspace/Index";
            case LAB -> "/Admin/LabWorkspace/Index";
            case PHARMACY -> "/Admin/PharmacyWorkspace/Index";
            case CASHIER, ACCOUNTING -> "/Admin/CashierWorkspace/Index";
            case EMERGENCY -> "/Admin/EmergencyWorkspace/Index";
            case PATIENT -> "/Profile/Index";
        };
    }

    public String getLabel() { return label; }

    public boolean allows(Workspace role) {
        if (this == PATIENT) return role == PATIENT;
        if (role == ADMIN || role == this) return true;
        return this == CASHIER && role == ACCOUNTING;
    }

    public static Optional<Workspace> fromStaffRole(String role) {
        if (role == null) return Optional.empty();
        return Arrays.stream(values())
                .filter(space -> space.staffAliases.stream().anyMatch(role.strip()::equalsIgnoreCase))
                .findFirst();
    }

    public static Optional<Workspace> fromSlug(String slug) {
        return Arrays.stream(values()).filter(space -> space.slug.equals(slug)).findFirst();
    }
}
