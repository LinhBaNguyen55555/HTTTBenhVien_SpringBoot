package com.benhvien.htttbenhvien.service;

import org.springframework.stereotype.Component;

@Component
public class RevenueSource {
    private final PrescriptionPayments payments;
    public RevenueSource(PrescriptionPayments payments) { this.payments=payments; }

    // Each receipt contributes its own date and amount, never the previous lab total.
    public String transactions() {
        if(!payments.enabled()) return "dbo.Invoices";
        return """
            (SELECT InvoiceID, PatientID, TotalAmount, PatientAmount, BhytAmount, DiscountAmount,
                    PaymentDate, PaymentMethod, Status FROM dbo.Invoices
             UNION ALL
             SELECT pp.InvoiceID, i.PatientID, pp.TotalAmount, pp.TotalAmount, 0, 0,
                    pp.PaymentDate, pp.PaymentMethod, 'DaThanhToan'
             FROM dbo.PrescriptionPayments pp JOIN dbo.Invoices i ON pp.InvoiceID=i.InvoiceID
             WHERE pp.PaymentDate IS NOT NULL)
            """;
    }
}
