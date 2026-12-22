package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.PaymentRequest;
import com.benhvien.htttbenhvien.dto.response.CashierBoard;
import com.benhvien.htttbenhvien.dto.response.InvoicePrint;
import com.benhvien.htttbenhvien.repository.CashierRepository;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CashierBilling {
    static final String EMERGENCY = "CapCuu_ChuaThanhToan";
    public static final Set<String> DEBT_STATUSES = java.util.stream.Stream.concat(
            DoctorBilling.UNPAID.stream(),java.util.stream.Stream.of(EMERGENCY))
            .collect(java.util.stream.Collectors.toUnmodifiableSet());
    static final String EXCESS_REDUCTION = "Tổng tiền BHYT và giảm giá không được vượt quá tổng giá trị hóa đơn.";
    private final CashierRepository repository;
    private final VnPayService vnPay;

    private final PaymentLedger ledger;
    public CashierBilling(CashierRepository repository, VnPayService vnPay,PaymentLedger ledger) {
        this.repository = repository;
        this.vnPay = vnPay;
        this.ledger = ledger;
    }

    public CashierBoard dashboard() {
        var rows = repository.dashboard(DoctorBilling.UNPAID, EMERGENCY, DoctorBilling.PAID);
        // Preserve SQL order. An invoice without details still contributes to its group's total.
        var byInvoice = rows.stream().collect(Collectors.groupingBy(
                CashierRepository.Row::InvoiceID, LinkedHashMap::new, Collectors.toList()));
        var invoices = byInvoice.values().stream().map(lines -> {
            var row = lines.getFirst();
            var details = lines.stream().filter(line -> line.ItemName() != null)
                    .map(line -> new CashierBoard.Detail(line.ItemName(), line.Quantity())).toList();
            return new CashierBoard.Invoice(row.InvoiceID(), row.Status(), row.PaymentMethod(),
                    row.FullName(), row.Phone(), row.date(), row.TotalAmount(), row.BhytAmount(),
                    row.DiscountAmount(), row.reduction(), row.PatientAmount(), details);
        }).toList();
        return new CashierBoard(
                group(invoices, DoctorBilling.UNPAID, CashierBoard.Invoice::TotalAmount),
                group(invoices, DoctorBilling.PAID, CashierBoard.Invoice::PatientAmount),
                group(invoices, Set.of(EMERGENCY), CashierBoard.Invoice::TotalAmount),
                ledger.enabled());
    }

    private static CashierBoard.Group group(List<CashierBoard.Invoice> invoices, Set<String> states,
                                            Function<CashierBoard.Invoice,BigDecimal> amount) {
        var rows = invoices.stream().filter(row -> states.contains(row.Status())).toList();
        return new CashierBoard.Group(rows, rows.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Transactional
    public String collect(PaymentRequest request) {
        int id = request.invoiceId();
        BigDecimal insurance = request.bhytAmount(), discount = request.discountAmount();
        String method = request.paymentMethod(), ip = request.ip();
        var rows = repository.lock(id);
        if (rows.isEmpty()) throw new IllegalArgumentException("Không tìm thấy hóa đơn.");
        var invoice = rows.getFirst();
        String status = Objects.toString(invoice.get("Status"),"");
        if (DoctorBilling.PAID.contains(status)) throw new IllegalArgumentException("Hóa đơn này đã được thanh toán.");
        if (!collectible(status)) throw new IllegalArgumentException("Hóa đơn chưa ở trạng thái chờ thanh toán.");
        if (!validAmount(insurance) || !validAmount(discount)) throw new IllegalArgumentException("Vui lòng kiểm tra số tiền BHYT và giảm giá.");
        if (!Set.of("Tiền mặt","Chuyển khoản","Thẻ tín dụng","VNPay").contains(method)) throw new IllegalArgumentException("Phương thức thanh toán không hợp lệ.");
        ledger.requireNoReview(id,null);
        var due = amountDue((BigDecimal)invoice.get("total"),insurance,discount);
        if (method.equals("VNPay")) return vnPay.cashierUrl(id,due,insurance,discount,ip);
        repository.settle(insurance, discount, due, method, id);
        return null;
    }

    public InvoicePrint print(int key, HospitalPrincipal user) {
        var invoice = repository.printHeader(key, user.employeeId(), user.role() == Workspace.DOCTOR ? 1 : 0).stream()
                .findFirst().orElseThrow(DoctorVisitService::missing);
        boolean paid = DoctorBilling.PAID.contains(Objects.toString(invoice.Status(), ""));
        return new InvoicePrint(invoice, paid, repository.printLines(key));
    }

    static boolean collectible(String status) {
        return DEBT_STATUSES.contains(status);
    }

    static BigDecimal amountDue(BigDecimal total,BigDecimal insurance,BigDecimal discount) {
        if (!validAmount(total) || !validAmount(insurance) || !validAmount(discount))
            throw new IllegalArgumentException("Vui lòng kiểm tra số tiền hóa đơn, BHYT và giảm giá.");
        if (insurance.add(discount).compareTo(total)>0) throw new IllegalArgumentException(EXCESS_REDUCTION);
        return total.subtract(insurance).subtract(discount);
    }

    private static boolean validAmount(BigDecimal value) {
        return value != null && value.signum() >= 0 && value.stripTrailingZeros().scale() <= 2
                && value.compareTo(BigDecimal.TEN.pow(16)) < 0;
    }
}
