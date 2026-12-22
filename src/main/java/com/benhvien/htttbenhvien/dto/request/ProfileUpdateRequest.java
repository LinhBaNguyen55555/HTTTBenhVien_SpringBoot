package com.benhvien.htttbenhvien.dto.request;

import java.time.LocalDate;
import java.util.Map;

/** null là trường không gửi, khác với chuỗi rỗng do người dùng xóa. */
public record ProfileUpdateRequest(String fullName, LocalDate dob, boolean gender, String citizenId,
                                   String bhytCode, String email, String address, String occupation,
                                   String workplaceOrSchool, String personalMedicalHistory) {
    public static ProfileUpdateRequest from(Map<String,String> input) {
        String gender = input.get("Gender");
        if (!"true".equals(gender) && !"false".equals(gender))
            throw new IllegalArgumentException("Vui lòng chọn giới tính.");
        return new ProfileUpdateRequest(input.get("FullName"), LocalDate.parse(input.getOrDefault("Dob","")),
                Boolean.parseBoolean(gender), input.get("CitizenId"), input.get("BhytCode"),
                input.get("Email"), input.get("Address"), input.get("Occupation"),
                input.get("WorkplaceOrSchool"), input.get("PersonalMedicalHistory"));
    }

    @Override public String toString() { return "ProfileUpdateRequest[redacted]"; }
}
