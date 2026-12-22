package com.benhvien.htttbenhvien.dto.request;

import java.util.Map;

public record PatientDirectoryRequest(String fullName, String citizenId, String bhytCode, String phone,
                                      String email, String address, String notes, String occupation,
                                      String workplaceOrSchool, String familyMedicalHistory,
                                      String personalMedicalHistory, String dob, String gender, boolean removeAvatar) {
    public static PatientDirectoryRequest from(Map<String,String> form) {
        return new PatientDirectoryRequest(form.get("FullName"), form.get("CitizenId"), form.get("BhytCode"),
                form.get("Phone"), form.get("Email"), form.get("Address"), form.get("Notes"),
                form.get("Occupation"), form.get("WorkplaceOrSchool"), form.get("FamilyMedicalHistory"),
                form.get("PersonalMedicalHistory"), form.getOrDefault("Dob",""), form.getOrDefault("Gender",""),
                Boolean.parseBoolean(form.get("RemoveAvatar")));
    }

    @Override public String toString() { return "PatientDirectoryRequest[redacted]"; }
}
