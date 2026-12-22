package com.benhvien.htttbenhvien.dto.request;

import java.util.List;
import org.springframework.util.MultiValueMap;

public record InvoiceRequest(String recordId, String patientId, String bhytAmount, String discountAmount,
                             String method, String status, String notes, List<String> detailIds,
                             List<String> types, List<String> names, List<String> quantities, List<String> prices) {
    public static InvoiceRequest from(MultiValueMap<String,String> form) {
        return new InvoiceRequest(form.getFirst("RecordId"), form.getFirst("PatientId"),
                form.getFirst("BhytAmount"), form.getFirst("DiscountAmount"),
                form.getFirst("PaymentMethod"), form.getFirst("Status"), form.getFirst("Notes"),
                values(form, "DetailIds"), values(form, "ItemTypes"), values(form, "ItemNames"),
                values(form, "ItemQuantities"), values(form, "ItemPrices"));
    }

    // Preserve the submitted order, including blank IDs for new lines.
    private static List<String> values(MultiValueMap<String,String> form, String key) {
        return List.copyOf(form.getOrDefault(key, List.of()));
    }

    @Override public String toString() { return "InvoiceRequest[redacted]"; }
}
