package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;

public record InvoiceRow(int InvoiceID, Integer PatientID, Integer RecordID, String FullName,
                         BigDecimal BhytAmount, BigDecimal DiscountAmount, BigDecimal TotalAmount,
                         BigDecimal PatientAmount, String PaymentMethod, String Notes, String displayStatus,
                         String date, String shortDate) {
    public record Line(int InvDetailID, String ItemName, String ItemType, Integer Quantity,
                       BigDecimal UnitPrice, BigDecimal amount) {
        @Override public String toString() { return "InvoiceLine[redacted]"; }
    }
    @Override public String toString() { return "InvoiceRow[redacted]"; }
}
