package com.benhvien.htttbenhvien.dto.request;

import java.util.List;
import org.springframework.util.MultiValueMap;

public record PrescriptionRequest(String recordId, String doctorId, String status, String note,
                                  List<String> medicineIds, List<String> quantities, List<String> dosages) {
    public static PrescriptionRequest from(MultiValueMap<String,String> form) {
        return new PrescriptionRequest(form.getFirst("RecordId"), form.getFirst("DoctorId"),
                form.getFirst("Status"), form.getFirst("Note"),
                List.copyOf(form.getOrDefault("MedicineIds", List.of())),
                List.copyOf(form.getOrDefault("Quantities", List.of())),
                List.copyOf(form.getOrDefault("Dosages", List.of())));
    }

    @Override public String toString() { return "PrescriptionRequest[redacted]"; }
}
