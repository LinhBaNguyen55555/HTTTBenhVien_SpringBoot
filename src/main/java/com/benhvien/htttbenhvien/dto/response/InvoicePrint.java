package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record InvoicePrint(Header invoice, boolean paid, List<Line> lines) {
    public record Header(int InvoiceId, Integer RecordId, String FullName, String Phone, String BhytCode,
                         String date, String Status, BigDecimal BhytAmount, BigDecimal DiscountAmount,
                         BigDecimal TotalAmount, BigDecimal PatientAmount, String PaymentMethod) {
        @Override public String toString() { return "InvoiceHeader[redacted]"; }
    }
    public record Line(String ItemName, String ItemType, Integer Quantity, BigDecimal UnitPrice, BigDecimal amount) {
        @Override public String toString() { return "InvoiceItem[redacted]"; }
    }

    @Override public String toString() { return "InvoicePrint[redacted]"; }
}
