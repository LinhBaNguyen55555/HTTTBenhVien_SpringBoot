package com.benhvien.htttbenhvien.dto.request;

import java.util.Map;

public record MedicalRecordRequest(String patientId, String doctorId, String appointmentId, String visitDate,
                                   String symptoms, String diagnosis, String conclusion, String notes, String icdCode,
                                   String recordType, String targetDeptId, String admissionNotes, VitalSignsRequest vitals) {
    public static MedicalRecordRequest from(Map<String,String> form) {
        return new MedicalRecordRequest(field(form,"PatientId"), field(form,"DoctorId"), field(form,"AppointmentId"),
                form.get("VisitDate"), field(form,"Symptoms"), field(form,"Diagnosis"), field(form,"Conclusion"),
                field(form,"Notes"), field(form,"IcdCode"), form.get("RecordType"), field(form,"TargetDeptId"),
                field(form,"AdmissionNotes"), VitalSignsRequest.from(form));
    }

    private static String field(Map<String,String> form,String key) {
        String value=form.get(key);
        return value==null || value.isBlank()?null:value.strip();
    }

    @Override public String toString() { return "MedicalRecordRequest[redacted]"; }
}
