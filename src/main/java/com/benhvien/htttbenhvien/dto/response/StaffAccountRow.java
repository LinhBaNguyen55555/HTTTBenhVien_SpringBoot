package com.benhvien.htttbenhvien.dto.response;

public record StaffAccountRow(int AccountID, String Username, String RoleName, Boolean IsActive,
                              String FullName, String JobTitle, String DeptName) {
    // Both spellings are in use in the existing account templates.
    public int getAccountId() { return AccountID; }

    public record Edit(Integer EmpID, String Username, String RoleName, Boolean IsActive) {
        @Override public String toString() { return "AccountEdit[redacted]"; }
    }

    public record Summary(int AccountID, String Username, String RoleName, Boolean IsActive, String FullName) {
        @Override public String toString() { return "AccountSummary[redacted]"; }
    }

    @Override public String toString() { return "StaffAccountRow[redacted]"; }
}
