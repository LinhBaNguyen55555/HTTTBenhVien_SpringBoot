package com.benhvien.htttbenhvien.dto.request;

import java.math.BigDecimal;

public record PaymentRequest(int invoiceId, BigDecimal bhytAmount, BigDecimal discountAmount,
                             String paymentMethod, String ip) {
    @Override public String toString() { return "PaymentRequest[redacted]"; }
}
