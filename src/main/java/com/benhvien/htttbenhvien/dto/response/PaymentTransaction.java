package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;
import java.sql.Timestamp;

public record PaymentTransaction(long TransactionID, String Status, String Kind, BigDecimal Amount,
                                 Integer InvoiceID, Integer PrescriptionID, Integer CollectedBy,
                                 BigDecimal BhytAmount, BigDecimal DiscountAmount, boolean expired,
                                 Timestamp CreatedAt, Timestamp ExpiresAt) {
    @Override public String toString() { return "PaymentTransaction[redacted]"; }
}
