package com.benhvien.htttbenhvien.dto.request;

import java.time.LocalDate;
import java.util.Map;

public record WalkInRequest(String name, String phone, LocalDate dob, boolean gender, int doctor,
                            String address, String citizenId, String email, String occupation,
                            String workplace, String insurance, String reason) {
    public static WalkInRequest from(Map<String,String> form, LocalDate dob, int doctor) {
        String gender = form.get("Gender");
        if (!"Nam".equals(gender) && !"Nữ".equals(gender))
            throw new IllegalArgumentException("Vui lòng chọn giới tính.");
        return new WalkInRequest(form.getOrDefault("FullName","").strip(), form.getOrDefault("PhoneNumber","").strip(),
                dob, "Nam".equals(gender), doctor, field(form,"Address"), field(form,"CitizenId"),
                field(form,"Email"), field(form,"Occupation"), field(form,"WorkplaceOrSchool"),
                field(form,"BhytCode"), form.get("Reason"));
    }

    private static String field(Map<String,String> form, String key) {
        String value = form.get(key);
        return value == null || value.isBlank() ? null : value.strip();
    }

    @Override public String toString() { return "WalkInRequest[redacted]"; }
}
