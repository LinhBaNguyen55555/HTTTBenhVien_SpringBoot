package com.benhvien.htttbenhvien.dto.request;

import java.util.Map;

public record ServiceOrderRequest(String recordId, String serviceId, String doctorId, String resultValue,
                                  String resultImages, String executeDate, String status) {
    public static ServiceOrderRequest from(Map<String,String> form) {
        return new ServiceOrderRequest(form.get("RecordId"), form.get("ServiceId"), form.get("DoctorId"),
                form.get("ResultValue"), form.get("ResultImages"), form.get("ExecuteDate"), form.get("Status"));
    }

    @Override public String toString() { return "ServiceOrderRequest[redacted]"; }
}
