package com.benhvien.htttbenhvien.service;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CashierBilling {
    static final String EMERGENCY = "CapCuu_ChuaThanhToan";
    public static final Set<String> DEBT_STATUSES = java.util.stream.Stream.concat(
            DoctorBilling.UNPAID.stream(),java.util.stream.Stream.of(EMERGENCY))
            .collect(java.util.stream.Collectors.toUnmodifiableSet());
    static final String EXCESS_REDUCTION = "Tổng tiền BHYT và giảm giá không được vượt quá tổng giá trị hóa đơn.";
    private final JdbcClient db;
    private final VnPayService vnPay;

    private final PaymentLedger ledger;
    public CashierBilling(JdbcClient db, VnPayService vnPay,PaymentLedger ledger) {
        this.db = db;
        this.vnPay = vnPay;
        this.ledger = ledger;
    }

    public Map<String,Object> dashboard() {
        var rows = db.sql("""
                SELECT i.InvoiceID, i.Status, i.PaymentMethod, p.FullName, p.Phone,
                       FORMAT(i.PaymentDate,'dd/MM/yyyy HH:mm') date,
                       COALESCE(i.TotalAmount,0) TotalAmount, COALESCE(i.BhytAmount,0) BhytAmount,
                       COALESCE(i.DiscountAmount,0) DiscountAmount,
                       COALESCE(i.BhytAmount,0)+COALESCE(i.DiscountAmount,0) reduction,
                       COALESCE(i.PatientAmount,i.TotalAmount,0) PatientAmount,
                       d.ItemName,d.Quantity
                FROM dbo.Invoices i LEFT JOIN dbo.Patients p ON p.PatientID=i.PatientID
                LEFT JOIN dbo.InvoiceDetails d ON d.InvoiceID=i.InvoiceID
                WHERE i.Status IN (:open) OR i.Status=:emergency OR
                      (i.Status IN (:paid) AND i.PaymentDate>=CONVERT(date,GETDATE())
                       AND i.PaymentDate<DATEADD(day,1,CONVERT(date,GETDATE())))
                ORDER BY i.InvoiceID DESC,d.InvDetailID
                """).param("open",DoctorBilling.UNPAID).param("emergency",EMERGENCY)
                    .param("paid",DoctorBilling.PAID).query().listOfRows();
        var invoices = new LinkedHashMap<Integer,Map<String,Object>>();
        var details = new HashMap<Integer,List<Map<String,Object>>>();
        for (var row : rows) {
            int id = (int)row.get("InvoiceID");
            var items = details.computeIfAbsent(id, unused -> new ArrayList<>());
            if (row.get("ItemName") != null) items.add(row);
            invoices.computeIfAbsent(id, unused -> {
                var invoice = new HashMap<>(row);
                invoice.put("details",items);
                return invoice;
            });
        }
        var view = new HashMap<String,Object>();
        addGroup(view,invoices.values(),DoctorBilling.UNPAID,"unpaidInvoices","TotalUnpaidCount","TotalUnpaidAmount","TotalAmount");
        addGroup(view,invoices.values(),DoctorBilling.PAID,"paidInvoices","TotalPaidCount","TotalRevenueToday","PatientAmount");
        addGroup(view,invoices.values(),Set.of(EMERGENCY),"emergencyInvoices","TotalEmergencyCount","TotalEmergencyAmount","TotalAmount");
        view.put("paymentLedgerEnabled", ledger.enabled());
        return view;
    }

    private static void addGroup(Map<String,Object> view, Collection<Map<String,Object>> invoices,
                                 Set<String> states,String name,String count,String sum,String amount) {
        var group = invoices.stream().filter(row -> states.contains(row.get("Status"))).toList();
        view.put(name,group);
        view.put(count,group.size());
        view.put(sum,group.stream().map(row -> (BigDecimal)row.get(amount)).reduce(BigDecimal.ZERO,BigDecimal::add));
    }

    @Transactional
    public String collect(int id,BigDecimal insurance,BigDecimal discount,String method,String ip) {
        var rows = db.sql("SELECT Status,COALESCE(TotalAmount,0) total FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE InvoiceID=?")
                     .param(id).query().listOfRows();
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
        db.sql("""
               UPDATE dbo.Invoices SET BhytAmount=?,DiscountAmount=?,PatientAmount=?,Status='DaThanhToan',
                   PaymentMethod=?,PaymentDate=GETDATE() WHERE InvoiceID=?
               """).param(insurance).param(discount).param(due).param(method).param(id).update();
        return null;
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
