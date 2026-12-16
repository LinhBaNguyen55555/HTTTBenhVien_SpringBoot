package com.benhvien.htttbenhvien.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class VitalSigns {
    private VitalSigns() {}

    static Map<String,Object> fromForm(Map<String,String> form) {
        var values = new HashMap<String,Object>();
        String pressure = text(form, "BloodPressure");
        if (pressure != null && (pressure.length() > 10 || pressure.contains("|") || pressure.contains(";")))
            throw new IllegalArgumentException("Huyết áp không hợp lệ.");
        values.put("BloodPressure", pressure);
        try {
            for (String field : List.of("PulseRate", "Height", "SpO2")) {
                String value = text(form, field);
                values.put(field, value == null ? null : Integer.valueOf(value));
            }
            for (String field : List.of("Temperature", "Weight")) {
                String value = text(form, field);
                values.put(field, value == null ? null : new BigDecimal(value.replace(',', '.')));
            }
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("Vui lòng kiểm tra định dạng các chỉ số sinh tồn.");
        }
        return values;
    }

    private static String text(Map<String,String> form, String field) {
        String value = form.get(field);
        return value == null || value.isBlank() ? null : value.strip();
    }
}
