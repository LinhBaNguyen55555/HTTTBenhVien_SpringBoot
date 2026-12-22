package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;
import java.sql.Timestamp;

public record PrescriptionReceipt(int PrescriptionID, int InvoiceID, Timestamp PaymentDate, BigDecimal TotalAmount) {
    public record Link(int InvoiceID, Timestamp PaymentDate) {}
    @Override public String toString() { return "PrescriptionReceipt[redacted]"; }
}
