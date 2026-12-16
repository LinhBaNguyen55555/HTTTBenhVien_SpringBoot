package com.benhvien.htttbenhvien.controller;

import org.springframework.web.bind.annotation.GetMapping;

@SitePage
public class ServiceController {
    private final org.springframework.jdbc.core.simple.JdbcClient db;
    ServiceController(org.springframework.jdbc.core.simple.JdbcClient db) { this.db = db; }

    @GetMapping("/Service/BangGia")
    String bangGia(org.springframework.ui.Model model) {
        model.addAttribute("services", db.sql("SELECT ServiceName,Description,BasePrice FROM dbo.MedicalServices ORDER BY ServiceName").query().listOfRows());
        return "Service/BangGia";
    }

    @GetMapping({"/Service", "/Service/TongQuat"})
    String tongQuat() { return "Service/TongQuat"; }

    @GetMapping({"/Service/TamSoatUngThu"})
    String tamSoatUngThu() { return "Service/TamSoatUngThu"; }
}
