package com.benhvien.htttbenhvien.controller.admin;

import java.math.BigDecimal;
import static com.benhvien.htttbenhvien.service.RevenueSource.PAID;
import static com.benhvien.htttbenhvien.service.RevenueSource.RECEIVED;
import java.time.*;
import java.util.*;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import com.benhvien.htttbenhvien.service.RevenueSource;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class FinancialReportController {
    private final JdbcClient db;
    private final RevenueSource revenue;
    public FinancialReportController(JdbcClient db, RevenueSource revenue) { this.db=db; this.revenue=revenue; }

    @GetMapping({"/Admin/FinancialReport","/Admin/FinancialReport/Index"})
    String index(@RequestParam(required=false) Integer month,@RequestParam(required=false) Integer year,
                 @RequestParam(defaultValue="this_month") String timeRange,Model model) {
        var now=YearMonth.now();
        int selectedYear=year==null ? now.getYear() : year;
        int selectedMonth=month==null ? now.getMonthValue() : month;
        if(selectedMonth<1 || selectedMonth>12 || selectedYear<1753 || selectedYear>9998) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        boolean all="all_time".equals(timeRange), yearly="this_year".equals(timeRange), custom="custom_month".equals(timeRange);
        var period=custom ? YearMonth.of(selectedYear,selectedMonth) : now;
        var start=yearly ? LocalDate.of(now.getYear(),1,1) : period.atDay(1);
        var end=yearly ? start.plusYears(1) : start.plusMonths(1);
        var params=all ? Map.<String,LocalDate>of() : Map.of("start",start,"end",end);
        var filter=PAID.formatted(revenue.transactions())+(all?"":" AND i.PaymentDate>=:start AND i.PaymentDate<:end");
        model.addAttribute("timeRange",all || yearly || custom ? timeRange : "this_month");
        model.addAttribute("selectedYear",selectedYear);
        model.addAttribute("selectedMonth",selectedMonth);
        model.addAttribute("years",IntStream.iterate(now.getYear(),y->y>=2020,y->y-1).boxed().toList());
        model.addAttribute("reportTitle",all?"Toàn thời gian":yearly?"Năm "+now.getYear():"Tháng "+period.getMonthValue()+"/"+period.getYear());
        model.addAttribute("chartTitle","Biểu đồ dòng tiền (Theo "+(all?"năm":yearly?"tháng":"ngày")+")");
        model.addAllAttributes(db.sql("SELECT COALESCE(SUM("+RECEIVED+"),0) totalRevenue, COUNT(*) totalTransactions, "+
                "COALESCE(SUM(COALESCE(i.BhytAmount,0)+COALESCE(i.DiscountAmount,0)),0) totalDiscount "+filter)
                .params(params).query().singleRow());
        if (!all) {
            var previousStart = yearly ? start.minusYears(1) : start.minusMonths(1);
            model.addAttribute("previousPeriod", yearly ? "năm trước" : "tháng trước");
            model.addAttribute("previousRevenue", db.sql("SELECT COALESCE(SUM("+RECEIVED+"),0) " + filter)
                    .params(Map.of("start",previousStart,"end",start)).query(BigDecimal.class).single());
        }
        model.addAttribute("totalUnpaid",db.sql("""
                SELECT COALESCE(SUM(TotalAmount),0) FROM dbo.Invoices WHERE Status IN ('ChuaThanhToan',N'Chưa thanh toán','Pending',N'Mới','New','Unpaid')
                """).query(BigDecimal.class).single());
        String part=all?"YEAR":yearly?"MONTH":"DAY";
        Map<Integer,BigDecimal> amounts=new TreeMap<>();
        db.sql("SELECT "+part+"(i.PaymentDate) bucket,SUM("+RECEIVED+") amount "+filter+" GROUP BY "+part+"(i.PaymentDate)")
                .params(params).query().listOfRows().forEach(row->amounts.put((Integer)row.get("bucket"),(BigDecimal)row.get("amount")));
        int first=all ? amounts.keySet().stream().findFirst().orElse(now.getYear()) : 1;
        int last=all ? Math.max(first,now.getYear()) : yearly ? 12 : period.lengthOfMonth();
        var buckets=all && amounts.isEmpty() ? List.<Integer>of() : IntStream.rangeClosed(first,last).boxed().toList();
        model.addAttribute("chartLabels",buckets.stream().map(i->all?"Năm "+i:yearly?"Tháng "+i:i+"/"+period.getMonthValue()).toList());
        model.addAttribute("chartData",buckets.stream().map(i->amounts.getOrDefault(i,BigDecimal.ZERO)).toList());
        var methods=db.sql("SELECT COALESCE(i.PaymentMethod,N'Tiền mặt') method,SUM("+RECEIVED+") amount "+filter+
                " GROUP BY COALESCE(i.PaymentMethod,N'Tiền mặt') ORDER BY method").params(params).query().listOfRows();
        model.addAttribute("pieLabels",methods.stream().map(row->row.get("method")).toList());
        model.addAttribute("pieData",methods.stream().map(row->row.get("amount")).toList());
        model.addAttribute("topTransactions",db.sql("""
                SELECT TOP(5) i.InvoiceID, FORMAT(i.PaymentDate,'dd/MM/yyyy HH:mm') paymentDate,
                    (SELECT p.FullName FROM dbo.Patients p WHERE p.PatientID=i.PatientID) fullName,
                    i.PaymentMethod, i.PatientAmount
                """+filter+" ORDER BY i.PatientAmount DESC,i.InvoiceID DESC").params(params).query().listOfRows());
        return "Areas/Admin/FinancialReport/Index";
    }
}
