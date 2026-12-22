package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.response.AdminDashboard;
import com.benhvien.htttbenhvien.repository.AdminDashboardRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AdminDashboardService {
    private static final DateTimeFormatter TODAY = DateTimeFormatter.ofPattern("'Ngày' dd 'tháng' MM 'năm' yyyy");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM");
    private static final Map<String,String> STATUS_LABELS = Map.of("New","Mới","Confirmed","Xác nhận","Completed","Hoàn thành","Cancelled","Đã hủy","Pending","Đang chờ");
    private static final Map<String,String> PAYMENT_LABELS = Map.of("Cash","Tiền mặt","Transfer","Chuyển khoản","CreditCard","Thẻ tín dụng","BHYT","Bảo hiểm y tế");

    private final AdminDashboardRepository repository;
    private final PrescriptionPayments payments;

    public AdminDashboard dashboard(int days) {
        int period = days == 30 ? 30 : 7;
        LocalDate today = LocalDate.now();
        boolean includeReceipts = payments.enabled();
        var stats = repository.stats(today, includeReceipts);
        var recentAppointments = repository.recentAppointments();
        var recentPatients = repository.recentPatients();
        var recentInvoices = repository.recentInvoices(includeReceipts);

        var dates = today.minusDays(period - 1).datesUntil(today.plusDays(1)).toList();
        var counts = new HashMap<LocalDate,Integer>();
        repository.dailyAppointments(dates.getFirst(), today.plusDays(1))
                .forEach(row -> counts.put(row.day(), row.amount()));
        var appointments = new AdminDashboard.Chart<>(dates.stream().map(DAY::format).toList(),
                dates.stream().map(date -> counts.getOrDefault(date, 0)).toList());
        var statuses = repository.appointmentStatuses();
        var methods = repository.paidByMethod(includeReceipts);
        var departments = repository.topDepartments();
        return new AdminDashboard(period, today.format(TODAY), stats, recentAppointments, recentPatients,
                recentInvoices, appointments,
                new AdminDashboard.Chart<>(statuses.stream().map(row -> translate(row.label(), STATUS_LABELS)).toList(),
                        statuses.stream().map(AdminDashboardRepository.Count::amount).toList()),
                new AdminDashboard.Chart<>(methods.stream().map(row -> translate(row.label(), PAYMENT_LABELS)).toList(),
                        methods.stream().map(AdminDashboardRepository.Amount::amount).toList()),
                new AdminDashboard.Chart<>(departments.stream().map(row -> String.valueOf(row.label())).toList(),
                        departments.stream().map(AdminDashboardRepository.Count::amount).toList()));
    }

    private static String translate(String label, Map<String,String> translations) {
        return translations.getOrDefault(String.valueOf(label), String.valueOf(label));
    }
}
