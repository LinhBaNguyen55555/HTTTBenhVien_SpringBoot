package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.MedicalRecordRequest;
import com.benhvien.htttbenhvien.dto.request.VitalSignsRequest;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

final class VitalSigns {
    private VitalSigns() {}

    static Map<String,Object> parse(VitalSignsRequest input) {
        var values = new HashMap<String,Object>();
        String pressure = text(input.pressure());
        if (pressure != null && (pressure.length() > 10 || pressure.contains("|") || pressure.contains(";")))
            throw new IllegalArgumentException("Huyết áp không hợp lệ.");
        values.put("BloodPressure", pressure);
        try {
            values.put("PulseRate", integer(input.pulse()));
            values.put("Height", integer(input.height()));
            values.put("SpO2", integer(input.oxygen()));
            values.put("Temperature", decimal(input.temperature()));
            values.put("Weight", decimal(input.weight()));
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("Vui lòng kiểm tra định dạng các chỉ số sinh tồn.");
        }
        return values;
    }

    static Map<String,Object> recordValues(MedicalRecordRequest request) {
        var values = parse(request.vitals());
        values.put("Symptoms", request.symptoms());
        values.put("Diagnosis", request.diagnosis());
        values.put("Conclusion", request.conclusion());
        values.put("Notes", request.notes());
        values.put("IcdCode", request.icdCode());
        values.put("RecordType", text(request.recordType()));
        return values;
    }

    private static Integer integer(String raw) {
        String value = text(raw);
        return value == null ? null : Integer.valueOf(value);
    }

    private static BigDecimal decimal(String raw) {
        String value = text(raw);
        return value == null ? null : new BigDecimal(value.replace(',', '.'));
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
