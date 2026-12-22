package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record PrescriptionPrint(Map<String,Object> order, List<Map<String,Object>> lines, BigDecimal total) {
    @Override public String toString() { return "PrescriptionPrint[redacted]"; }
}
