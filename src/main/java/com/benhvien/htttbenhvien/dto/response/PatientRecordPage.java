package com.benhvien.htttbenhvien.dto.response;

import com.benhvien.htttbenhvien.dto.response.ProfileOverview.Doctor;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record PatientRecordPage(RecordDetails record, PatientProfile patient, List<PrescriptionItem> prescriptions,
                                Map<Integer,String> prescriptionLabels, Map<Integer,List<Line>> detailsByPrescription,
                                List<ServiceResult> services) {
    public record Disease(String icdCode, String diseaseName) {}
    public record History(Integer recordId, LocalDateTime visitDate, Doctor doctor, Disease icdEntry) {}
    public record RecordDetails(Integer recordId, LocalDateTime visitDate, Doctor doctor, Disease icdEntry,
                                String recordType, String bloodPressure, Integer pulseRate, BigDecimal temperature,
                                Integer spO2, Integer height, BigDecimal weight, String symptoms, String conclusion,
                                String notes) {}
    public record PrescriptionItem(Integer prescriptionId, LocalDateTime createDate, String note) {}
    public record MedicineItem(String medicineName, String activeIngredient, String unit) {}
    public record Line(MedicineItem medicine, Integer quantity, String dosage) {}
    public record ServiceItem(String serviceName) {}
    public record Result(ServiceItem service, LocalDateTime executeDate, String resultValue) {}
    public record ServiceResult(Result result, String doctorName, String statusLabel, List<String> images) {}
}
