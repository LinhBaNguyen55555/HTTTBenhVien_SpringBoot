package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.FinancialReportQuery;
import com.benhvien.htttbenhvien.service.FinancialReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequiredArgsConstructor
public class FinancialReportController {
    private final FinancialReportService reports;

    @GetMapping({"/Admin/FinancialReport","/Admin/FinancialReport/Index"})
    String index(@RequestParam(required=false) Integer month,@RequestParam(required=false) Integer year,
                 @RequestParam(defaultValue="this_month") String timeRange,Model model) {
        var report = reports.report(new FinancialReportQuery(month, year, timeRange));
        model.addAttribute("timeRange", report.timeRange());
        model.addAttribute("selectedYear", report.selectedYear());
        model.addAttribute("selectedMonth", report.selectedMonth());
        model.addAttribute("years", report.years());
        model.addAttribute("reportTitle", report.reportTitle());
        model.addAttribute("chartTitle", report.chartTitle());
        model.addAttribute("totalRevenue", report.totals().totalRevenue());
        model.addAttribute("totalTransactions", report.totals().totalTransactions());
        model.addAttribute("totalDiscount", report.totals().totalDiscount());
        if (report.previousPeriod() != null) {
            model.addAttribute("previousPeriod", report.previousPeriod());
            model.addAttribute("previousRevenue", report.previousRevenue());
        }
        model.addAttribute("totalUnpaid", report.totalUnpaid());
        model.addAttribute("chartLabels", report.chartLabels());
        model.addAttribute("chartData", report.chartData());
        model.addAttribute("pieLabels", report.pieLabels());
        model.addAttribute("pieData", report.pieData());
        model.addAttribute("topTransactions", report.topTransactions());
        return "Areas/Admin/FinancialReport/Index";
    }
}
