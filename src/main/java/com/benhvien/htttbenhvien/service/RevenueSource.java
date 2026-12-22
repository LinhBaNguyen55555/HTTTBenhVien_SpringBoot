package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.repository.RevenueRepository;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RevenueSource {
    // Shared with the admin dashboard.
    public static final String PAID = RevenueRepository.PAID;
    public static final String RECEIVED = RevenueRepository.RECEIVED;
    private final PrescriptionPayments payments;
    private final RevenueRepository repository;

    public String transactions() {
        return repository.transactions(payments.enabled());
    }

    public BigDecimal outstanding() {
        var debt = repository.invoiceDebt(CashierBilling.DEBT_STATUSES);
        return payments.enabled()
                ? debt.add(repository.drugDebt(DoctorBilling.PENDING_RX, DoctorBilling.PAID))
                : debt;
    }
}
