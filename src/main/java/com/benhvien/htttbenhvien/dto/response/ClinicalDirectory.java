package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;
import java.util.List;

public final class ClinicalDirectory {
    private ClinicalDirectory() {}
    public record Services(List<MedicalServiceRow> rows, BigDecimal minPrice, BigDecimal maxPrice) {}
    public record Diagnoses(List<IcdRow> rows, List<String> chapters) {}
}
