package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record FinancialReport(String timeRange, int selectedYear, int selectedMonth, List<Integer> years,
                              String reportTitle, String chartTitle, Totals totals,
                              String previousPeriod, BigDecimal previousRevenue, BigDecimal totalUnpaid,
                              List<String> chartLabels, List<BigDecimal> chartData,
                              List<String> pieLabels, List<BigDecimal> pieData,
                              List<Map<String,Object>> topTransactions) {
    public record Totals(BigDecimal totalRevenue, int totalTransactions, BigDecimal totalDiscount) {}
    public record Bucket(int bucket, BigDecimal amount) {}
    public record Method(String method, BigDecimal amount) {}
    @Override public String toString() { return "FinancialReport[redacted]"; }
}
