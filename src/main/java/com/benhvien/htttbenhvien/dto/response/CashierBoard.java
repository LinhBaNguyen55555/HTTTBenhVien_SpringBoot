package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record CashierBoard(Group unpaid, Group paid, Group emergency, boolean paymentLedgerEnabled) {
    public record Group(List<Invoice> invoices, BigDecimal amount) {}

    public record Invoice(int InvoiceID, String Status, String PaymentMethod, String FullName, String Phone,
                          String date, BigDecimal TotalAmount, BigDecimal BhytAmount, BigDecimal DiscountAmount,
                          BigDecimal reduction, BigDecimal PatientAmount, List<Detail> details) {
        @Override public String toString() { return "CashierInvoice[redacted]"; }
    }

    public record Detail(String ItemName, Integer Quantity) {
        @Override public String toString() { return "Detail[redacted]"; }
    }
}
