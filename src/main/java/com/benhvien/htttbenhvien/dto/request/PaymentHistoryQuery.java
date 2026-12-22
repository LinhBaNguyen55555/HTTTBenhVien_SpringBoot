package com.benhvien.htttbenhvien.dto.request;

public record PaymentHistoryQuery(boolean prescriptions, String search, String status) {
    @Override public String toString() { return "PaymentHistoryQuery[redacted]"; }
}
