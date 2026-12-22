package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.service.PublicDirectory;
import org.springframework.web.bind.annotation.GetMapping;

@SitePage
public class AboutController {
    private final PublicDirectory directory;
    AboutController(PublicDirectory directory) { this.directory = directory; }

    @GetMapping({"/About", "/About/Index"})
    String index(org.springframework.ui.Model model) {
        model.addAttribute("departments", directory.featuredDepartments());
        return "About/Index";
    }

    @GetMapping({"/About/LichSu"})
    String lichSu() { return "About/LichSu"; }

    @GetMapping({"/About/TamNhinSuMenh"})
    String tamNhinSuMenh() { return "About/TamNhinSuMenh"; }

    @GetMapping({"/About/CoSoVatChat"})
    String coSoVatChat() { return "About/CoSoVatChat"; }
}
