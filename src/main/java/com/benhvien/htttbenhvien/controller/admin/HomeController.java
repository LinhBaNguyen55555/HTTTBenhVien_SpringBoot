package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.response.AdminDashboard;
import com.benhvien.htttbenhvien.service.AdminDashboardService;
import com.benhvien.htttbenhvien.service.DoctorBilling;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller("adminHomeController")
@RequiredArgsConstructor
public class HomeController {
    private final AdminDashboardService dashboards;

    @GetMapping({"/Admin","/Admin/Home","/Admin/Home/Index"})
    String index(Model model, @RequestParam(defaultValue="7") int days) {
        var dashboard = dashboards.dashboard(days);
        model.addAttribute("period", dashboard.period());
        model.addAttribute("todayLabel", dashboard.todayLabel());
        model.addAttribute("stats", dashboard.stats());
        model.addAttribute("recentAppointments", dashboard.recentAppointments());
        model.addAttribute("recentPatients", dashboard.recentPatients());
        model.addAttribute("recentInvoices", dashboard.recentInvoices());
        model.addAttribute("paidStatuses", DoctorBilling.PAID);
        chart(model, "chart", dashboard.appointments());
        chart(model, "pie", dashboard.statuses());
        chart(model, "doughnut", dashboard.payments());
        chart(model, "radar", dashboard.departments());
        return "Areas/Admin/Home/Index";
    }

    private void chart(Model model, String name, AdminDashboard.Chart<?> chart) {
        model.addAttribute(name + "Labels", chart.labels());
        model.addAttribute(name + "Data", chart.data());
    }
}
