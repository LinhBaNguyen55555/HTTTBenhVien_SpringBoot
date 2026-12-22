package com.benhvien.htttbenhvien.dto.request;

import java.util.Map;

public final class EmergencyRequest {
    private EmergencyRequest() {}

    public record Triage(boolean anonymous, String phone, String matchedPatientId, String fullName, String age,
                         String gender, String address, String originalAddress, String doctorId,
                         String triageLevel, String triageNotes, VitalSignsRequest vitals) {
        public static Triage from(Map<String,String> form) {
            return new Triage(Boolean.parseBoolean(form.get("IsAnonymous")), field(form,"Phone"),
                    field(form,"MatchedPatientId"), field(form,"FullName"), field(form,"Age"),
                    form.get("Gender"), field(form,"Address"), form.getOrDefault("OriginalAddress","").strip(),
                    field(form,"DoctorId"), form.get("TriageLevel"), field(form,"TriageNotes"), VitalSignsRequest.from(form));
        }
        public String matchedGender() { return text(gender); }
        @Override public String toString() { return "Triage[redacted]"; }
    }

    public record Examination(String section, String symptoms, String diagnosis, String conclusion,
                              String icdCode, String notes, VitalSignsRequest vitals) {
        public static Examination from(Map<String,String> form) {
            return new Examination(form.getOrDefault("section",""), field(form,"Symptoms"), field(form,"Diagnosis"),
                    field(form,"Conclusion"), field(form,"IcdCode"), field(form,"Notes"), VitalSignsRequest.from(form));
        }
        @Override public String toString() { return "Examination[redacted]"; }
    }

    public record Disposition(String transferReason, String conclusion, String dischargeNotes,
                              String transferType, String targetDeptId, String targetHospital) {
        public static Disposition from(Map<String,String> form) {
            return new Disposition(field(form,"transferReason"), field(form,"conclusion"), field(form,"dischargeNotes"),
                    form.get("transferType"), form.get("targetDeptId"), field(form,"targetHospital"));
        }
        @Override public String toString() { return "Disposition[redacted]"; }
    }

    private static String field(Map<String,String> form, String key) {
        return text(form.get(key));
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
