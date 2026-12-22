package com.benhvien.htttbenhvien.dto.request;

public record ContactRequest(String name, String email, String phone, String subject, String message) {
    public boolean valid() {
        return !name.isBlank() && name.length() <= 100 && email.matches("[^@\\s]+@[^@\\s]+")
                && email.length() <= 100 && phone.length() <= 15 && !subject.isBlank()
                && subject.length() <= 200 && !message.isBlank();
    }
}
