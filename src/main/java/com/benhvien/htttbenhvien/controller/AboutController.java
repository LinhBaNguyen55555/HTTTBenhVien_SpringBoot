package com.benhvien.htttbenhvien.controller;

import org.springframework.web.bind.annotation.GetMapping;

@SitePage
public class AboutController {
    private final org.springframework.jdbc.core.simple.JdbcClient db;
    AboutController(org.springframework.jdbc.core.simple.JdbcClient db) { this.db = db; }

    @GetMapping({"/About", "/About/Index"})
    String index(org.springframework.ui.Model model) {
        model.addAttribute("departments", db.sql("""
                SELECT TOP (8) d.DeptID,d.DeptName,d.Location,t.DeptTypeName FROM dbo.Departments d
                JOIN dbo.DeptTypes t ON t.DeptTypeID=d.DeptTypeID WHERE t.DeptTypeName=N'Lâm sàng' ORDER BY d.DeptName
                """).query().listOfRows());
        return "About/Index";
    }

    @GetMapping({"/About/LichSu"})
    String lichSu() { return "About/LichSu"; }

    @GetMapping({"/About/TamNhinSuMenh"})
    String tamNhinSuMenh() { return "About/TamNhinSuMenh"; }

    @GetMapping({"/About/CoSoVatChat"})
    String coSoVatChat() { return "About/CoSoVatChat"; }
}
