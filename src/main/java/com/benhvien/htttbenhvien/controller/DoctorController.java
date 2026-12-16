package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.service.PublicDirectory;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@SitePage
public class DoctorController {
    private final PublicDirectory directory;
    DoctorController(PublicDirectory directory) { this.directory = directory; }

    @GetMapping({"/Doctor","/Doctor/Index"})
    String index(Model model) {
        model.addAttribute("doctors",directory.doctors(false));
        return "Doctor/Index";
    }

    @GetMapping({"/Doctor/Details","/Doctor/Details/{pathId}"})
    String details(@PathVariable(required=false) Integer pathId,@RequestParam(required=false) Integer id, Model model) {
        model.addAttribute("doctor",directory.doctor(pathId != null ? pathId : id != null ? id : 0));
        return "Doctor/Details";
    }
}
