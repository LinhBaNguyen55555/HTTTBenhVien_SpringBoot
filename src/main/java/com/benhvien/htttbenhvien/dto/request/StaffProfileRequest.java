package com.benhvien.htttbenhvien.dto.request;

public record StaffProfileRequest(String name, String phone, String email, Boolean gender,
                                  String oldPassword, String newPassword, String confirmation) {
    public boolean changesPassword() { return !oldPassword.isEmpty() || !newPassword.isEmpty(); }
    @Override public String toString() { return "StaffProfileRequest[redacted]"; }
}
