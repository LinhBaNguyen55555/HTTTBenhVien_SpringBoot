package com.benhvien.htttbenhvien.dto.response;

public record PatientDirectoryRow(int PatientID, String PatientCode, String FullName, String CitizenId,
                                  String BhytCode, String Dob, String date, Boolean Gender, String Address,
                                  String Phone, String Email, String Occupation, String WorkplaceOrSchool,
                                  String FamilyMedicalHistory, String PersonalMedicalHistory, String Notes, String AvatarUrl) {
    // Các biểu mẫu cũ dùng cả PatientID và PatientId.
    public int getPatientId() { return PatientID; }
    @Override public String toString() { return "PatientDirectoryRow[redacted]"; }
}
