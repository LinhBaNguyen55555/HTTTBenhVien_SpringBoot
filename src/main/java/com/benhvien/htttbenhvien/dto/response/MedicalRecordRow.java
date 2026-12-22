package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;

public record MedicalRecordRow(int RecordId, int PatientId, int DoctorId, Integer AppointmentId,
                               String IcdCode, String RecordType, String Symptoms, String Diagnosis,
                               String Conclusion, String Notes, String BloodPressure, Integer PulseRate,
                               BigDecimal Temperature, Integer Height, BigDecimal Weight, Integer SpO2,
                               String patientName, Boolean Gender, String doctorName, String DiseaseName,
                               String VisitDate, String date) {
    @Override public String toString() { return "MedicalRecordRow[redacted]"; }
}
