package com.benhvien.htttbenhvien.dto.request;

import java.util.Map;

public record EmergencyIdentity(String name, String dob, boolean gender, String phone, String address, String citizenId) {
    public static EmergencyIdentity from(Map<String,String> form) {
        String gender = form.get("gender");
        if (!"true".equals(gender) && !"false".equals(gender))
            throw new IllegalArgumentException("Vui lòng chọn giới tính.");
        return new EmergencyIdentity(field(form,"fullName"), field(form,"dob"), Boolean.parseBoolean(gender),
                field(form,"phone"), field(form,"address"), field(form,"citizenId"));
    }

    private static String field(Map<String,String> form, String key) {
        String value = form.get(key);
        return value == null || value.isBlank() ? null : value.strip();
    }

    @Override public String toString() { return "EmergencyIdentity[redacted]"; }
}
