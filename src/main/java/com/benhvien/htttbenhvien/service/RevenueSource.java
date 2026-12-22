package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.repository.RevenueRepository;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RevenueSource {
    private final PrescriptionPayments payments;
    private final RevenueRepository repository;

    public BigDecimal outstanding() {
        var debt = repository.invoiceDebt(CashierBilling.DEBT_STATUSES);
        return payments.enabled()
                ? debt.add(repository.drugDebt(DoctorBilling.PENDING_RX, DoctorBilling.PAID))
                : debt;
    }
}
