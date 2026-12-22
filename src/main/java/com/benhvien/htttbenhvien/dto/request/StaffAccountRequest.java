package com.benhvien.htttbenhvien.dto.request;

public record StaffAccountRequest(Integer postedId, Integer employeeId, String username, String role,
                                  boolean active, String initialPassword, String newPassword) {
    @Override public String toString() { return "StaffAccountRequest[redacted]"; }
}
