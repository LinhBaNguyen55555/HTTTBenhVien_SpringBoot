package com.benhvien.htttbenhvien.validation;

import java.time.LocalDate;
import java.util.regex.Pattern;

/** Server-side checks shared by self-service and hospital staff forms. */
public final class InputRules {
    private InputRules() {}

    private static final String LABEL = "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?";
    private static final Pattern EMAIL = Pattern.compile(
            "[a-z0-9!#$%&'*+/=?^_{|}~`-]+(?:\\.[a-z0-9!#$%&'*+/=?^_{|}~`-]+)*@"
                    + LABEL + "(?:\\." + LABEL + ")*", Pattern.CASE_INSENSITIVE);

    public static boolean validPhone(String phone) {
        return phone != null && phone.length() <= 15 && phone.matches("[+]?[0-9]{8,15}");
    }

    public static String phone(String raw) {
        String value = raw == null ? "" : raw.replaceAll("[ .-]", "");
        if (!validPhone(value)) throw new IllegalArgumentException("Số điện thoại không hợp lệ.");
        return value;
    }

    public static boolean validEmail(String email) {
        return email != null && email.length() <= 100 && email.indexOf('@') <= 64 && EMAIL.matcher(email).matches();
    }

    public static String optionalEmail(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String email = raw.strip();
        if (!validEmail(email)) throw new IllegalArgumentException("Vui lòng nhập email hợp lệ.");
        return email;
    }

    public static LocalDate birthDate(LocalDate date) {
        if (date == null) throw new IllegalArgumentException("Vui lòng nhập ngày sinh.");
        if (date.isAfter(LocalDate.now()))
            throw new IllegalArgumentException("Ngày sinh không được sau ngày hiện tại.");
        return date;
    }
}
