package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.service.PublicDirectory;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@SitePage
public class HomeController {
    private final PublicDirectory directory;
    HomeController(PublicDirectory directory) { this.directory = directory; }

    @GetMapping({"/","/Home","/Home/Index"})
    String index(Model model) {
        model.addAttribute("doctors",directory.doctors(true));
        model.addAttribute("latestNews",directory.latestNews());
        model.addAttribute("overview",directory.overview());
        return "Home/Index";
    }

    @GetMapping("/Home/Error")
    String error(jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response, Model model) {
        model.addAttribute("requestId", request.getRequestId());
        response.setHeader("Cache-Control", "no-store");
        return "Shared/Error";
    }

    @GetMapping("/Home/Privacy")
    String privacy() { return "Home/Privacy"; }
}
