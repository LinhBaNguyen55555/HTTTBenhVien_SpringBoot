package com.benhvien.htttbenhvien.dto.request;

import java.math.BigDecimal;

public record DispenseRequest(int prescriptionId, boolean collect, Integer employeeId, BigDecimal expectedAmount) {
    @Override public String toString() { return "DispenseRequest[redacted]"; }
}
