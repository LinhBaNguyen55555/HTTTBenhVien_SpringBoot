package com.benhvien.htttbenhvien.dto.request;

import com.benhvien.htttbenhvien.validation.InputRules;

public record ContactRequest(String name, String email, String phone, String subject, String message) {
    public boolean valid() {
        return !name.isBlank() && name.length() <= 100 && InputRules.validEmail(email)
                && phone.length() <= 15 && !subject.isBlank()
                && subject.length() <= 200 && !message.isBlank();
    }
}
