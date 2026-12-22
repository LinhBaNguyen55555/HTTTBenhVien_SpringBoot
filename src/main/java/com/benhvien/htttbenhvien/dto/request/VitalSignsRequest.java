package com.benhvien.htttbenhvien.dto.request;

import java.util.Map;

public record VitalSignsRequest(String pressure, String pulse, String temperature, String height,
                                String weight, String oxygen) {
    public static VitalSignsRequest from(Map<String,String> form) {
        return new VitalSignsRequest(form.get("BloodPressure"), form.get("PulseRate"), form.get("Temperature"),
                form.get("Height"), form.get("Weight"), form.get("SpO2"));
    }

    @Override public String toString() { return "VitalSignsRequest[redacted]"; }
}
