package com.benhvien.htttbenhvien.controller.admin;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import com.benhvien.htttbenhvien.service.RevenueSource;
import com.benhvien.htttbenhvien.service.DoctorBilling;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller("adminHomeController")
public class HomeController {
    private final JdbcClient db;
    private final RevenueSource revenue;
    public HomeController(JdbcClient db, RevenueSource revenue) { this.db=db; this.revenue=revenue; }

    @GetMapping({"/Admin","/Admin/Home","/Admin/Home/Index"})
    String index(Model model) {
        LocalDate today=LocalDate.now();
        model.addAttribute("todayLabel",today.format(DateTimeFormatter.ofPattern("'Ngày' dd 'tháng' MM 'năm' yyyy")));
        model.addAttribute("stats",db.sql("""
                SELECT (SELECT COUNT(*) FROM dbo.Patients) totalPatients,
                       (SELECT COUNT(*) FROM dbo.Employees) totalEmployees,
                       (SELECT COUNT(*) FROM dbo.Appointments WHERE AppDate>=:today AND AppDate<:tomorrow) todayAppointments,
                       (SELECT FORMAT(COALESCE(SUM(TotalAmount),0),'N0','vi-VN') FROM %s i WHERE PaymentDate>=:first AND PaymentDate<:next) monthlyRevenue,
                       (SELECT COUNT(*) FROM dbo.Medicines WHERE StockQuantity<=50) lowStockMedicine
                """.formatted(revenue.transactions())).param("today",today).param("tomorrow",today.plusDays(1)).param("first",today.withDayOfMonth(1))
                .param("next",today.withDayOfMonth(1).plusMonths(1)).query().singleRow());
        model.addAttribute("recentAppointments",db.sql("""
                SELECT TOP(5) p.FullName fullName, LEFT(p.FullName,1) initial, p.Phone phone,
                       FORMAT(a.AppDate,'dd/MM/yyyy HH:mm') date,a.Status status FROM dbo.Appointments a
                JOIN dbo.Patients p ON p.PatientID=a.PatientID ORDER BY a.AppDate DESC,a.AppID DESC
                """).query().listOfRows());
        model.addAttribute("recentPatients",db.sql("SELECT TOP(5) PatientID patientId,FullName fullName,Phone phone FROM dbo.Patients ORDER BY PatientID DESC").query().listOfRows());
        model.addAttribute("paidStatuses",DoctorBilling.PAID);
        model.addAttribute("recentInvoices",db.sql("""
                SELECT TOP(5) p.FullName fullName,FORMAT(COALESCE(i.TotalAmount,0),'N0','vi-VN') total,i.Status status
                FROM %s i JOIN dbo.Patients p ON p.PatientID=i.PatientID ORDER BY i.PaymentDate DESC,i.InvoiceID DESC
                """.formatted(revenue.transactions())).query().listOfRows());
        var week=IntStream.range(0,7).mapToObj(i->today.minusDays(6-i)).toList();
        var numbers=db.sql("""
                SELECT CAST(AppDate AS date) day, COUNT(*) amount FROM dbo.Appointments WHERE AppDate>=:start AND AppDate<:end
                GROUP BY CAST(AppDate AS date)
                """).param("start",week.getFirst()).param("end",today.plusDays(1)).query().listOfRows();
        Map<String,Object> counts=new HashMap<>();
        numbers.forEach(row->counts.put(row.get("day").toString(),row.get("amount")));
        model.addAttribute("chartLabels",week.stream().map(d->d.format(DateTimeFormatter.ofPattern("dd/MM"))).toList());
        model.addAttribute("chartData",week.stream().map(d->counts.getOrDefault(d.toString(),0)).toList());
        chart(model,"pie","""
                SELECT COALESCE(Status,N'Không rõ') label,COUNT(*) amount FROM dbo.Appointments GROUP BY Status
                """,Map.of("New","Mới","Confirmed","Xác nhận","Completed","Hoàn thành","Cancelled","Đã hủy","Pending","Đang chờ"));
        chart(model,"doughnut","""
                SELECT COALESCE(PaymentMethod,N'Khác') label,SUM(COALESCE(TotalAmount,0)) amount FROM %s i GROUP BY PaymentMethod
                """.formatted(revenue.transactions()),Map.of("Cash","Tiền mặt","Transfer","Chuyển khoản","CreditCard","Thẻ tín dụng","BHYT","Bảo hiểm y tế"));
        chart(model,"radar","""
                SELECT TOP(5) d.DeptName label, COUNT(*) amount FROM dbo.Appointments a JOIN dbo.Employees e ON e.EmpID=a.DoctorID
                JOIN dbo.Departments d ON d.DeptID=e.DeptID GROUP BY d.DeptName ORDER BY COUNT(*) DESC,d.DeptName
                """,Map.of());
        return "Areas/Admin/Home/Index";
    }

    private void chart(Model model,String name,String sql,Map<String,String> translations) {
        var rows=db.sql(sql).query().listOfRows();
        if (name.equals("radar") && rows.isEmpty()) {
            model.addAttribute("radarLabels",List.of("Khoa Nội","Khoa Ngoại","Sản","Nhi","Cấp cứu"));
            model.addAttribute("radarData",List.of(0,0,0,0,0));
            return;
        }
        var labels=rows.stream().map(row->String.valueOf(row.get("label"))).map(s->translations.getOrDefault(s,s)).toList();
        model.addAttribute(name+"Labels",labels);
        model.addAttribute(name+"Data",rows.stream().map(row->row.get("amount")).toList());
    }
}
