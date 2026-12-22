package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.service.PublicDirectory;
import org.springframework.web.bind.annotation.GetMapping;

@SitePage
public class ServiceController {
    private final PublicDirectory directory;
    ServiceController(PublicDirectory directory) { this.directory = directory; }

    @GetMapping("/Service/BangGia")
    String bangGia(org.springframework.ui.Model model) {
        model.addAttribute("services", directory.prices(false,false));
        return "Service/BangGia";
    }

    @GetMapping({"/Service", "/Service/TongQuat"})
    String tongQuat() { return "Service/TongQuat"; }

    @GetMapping({"/Service/TamSoatUngThu"})
    String tamSoatUngThu() { return "Service/TamSoatUngThu"; }
}
