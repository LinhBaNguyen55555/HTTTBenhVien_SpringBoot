package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.FinancialReportQuery;
import com.benhvien.htttbenhvien.dto.response.FinancialReport;
import com.benhvien.htttbenhvien.repository.FinancialReportRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class FinancialReportService {
    private final FinancialReportRepository repository;
    private final RevenueSource revenue;
    private final PrescriptionPayments payments;

    public FinancialReport report(FinancialReportQuery query) {
        YearMonth now = YearMonth.now();
        int year = query.year() == null ? now.getYear() : query.year();
        int month = query.month() == null ? now.getMonthValue() : query.month();
        if (month < 1 || month > 12 || year < 1753 || year > 9998)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);

        boolean all = "all_time".equals(query.timeRange());
        boolean yearly = "this_year".equals(query.timeRange());
        boolean custom = "custom_month".equals(query.timeRange());
        YearMonth period = custom ? YearMonth.of(year, month) : now;
        LocalDate start = yearly ? LocalDate.of(now.getYear(), 1, 1) : period.atDay(1);
        LocalDate end = yearly ? start.plusYears(1) : start.plusMonths(1);
        var window = new FinancialReportRepository.Period(start, end, all, yearly, payments.enabled());
        var totals = repository.totals(window);
        BigDecimal previous = all ? null : repository.previousRevenue(window,
                yearly ? start.minusYears(1) : start.minusMonths(1));
        BigDecimal debt = revenue.outstanding();

        var amounts = new TreeMap<Integer,BigDecimal>();
        repository.buckets(window).forEach(row -> amounts.put(row.bucket(), row.amount()));
        int first = all ? amounts.keySet().stream().findFirst().orElse(now.getYear()) : 1;
        int last = all ? Math.max(first, now.getYear()) : yearly ? 12 : period.lengthOfMonth();
        var buckets = all && amounts.isEmpty() ? List.<Integer>of() : IntStream.rangeClosed(first, last).boxed().toList();
        var methods = repository.methods(window);
        return new FinancialReport(
                all || yearly || custom ? query.timeRange() : "this_month", year, month,
                IntStream.iterate(now.getYear(), y -> y >= 2020, y -> y - 1).boxed().toList(),
                all ? "Toàn thời gian" : yearly ? "Năm " + now.getYear() : "Tháng " + period.getMonthValue() + "/" + period.getYear(),
                "Biểu đồ dòng tiền (Theo " + (all ? "năm" : yearly ? "tháng" : "ngày") + ")",
                totals, all ? null : yearly ? "năm trước" : "tháng trước", previous, debt,
                buckets.stream().map(i -> all ? "Năm " + i : yearly ? "Tháng " + i : i + "/" + period.getMonthValue()).toList(),
                buckets.stream().map(i -> amounts.getOrDefault(i, BigDecimal.ZERO)).toList(),
                methods.stream().map(FinancialReport.Method::method).toList(),
                methods.stream().map(FinancialReport.Method::amount).toList(),
                repository.topTransactions(window));
    }
}
