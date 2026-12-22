package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.service.PublicDirectory;
import java.util.List;
import java.util.Locale;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@SitePage
public class SpecialtyController {
    private final PublicDirectory directory;
    SpecialtyController(PublicDirectory directory) { this.directory = directory; }

    @GetMapping({"/Specialty","/Specialty/Index"})
    String index(Model model) {
        model.addAttribute("clinical",directory.group("Lâm sàng",List.of("fa-heartbeat","fa-brain","fa-bone","fa-baby","fa-heart","fa-user-md","fa-ambulance","fa-procedures")));
        model.addAttribute("paraclinical",directory.group("Cận lâm sàng",List.of("fa-flask","fa-x-ray","fa-pills","fa-diagnoses")));
        model.addAttribute("emergency",directory.group("Cấp cứu",List.of("fa-ambulance")));
        return "Specialty/Index";
    }

    @GetMapping({"/Specialty/Details","/Specialty/Details/{pathId}"})
    String details(@RequestParam(required=false) Integer id,@PathVariable(required=false) Integer pathId,Model model) {
        int key = pathId != null ? pathId : id != null ? id : 0;
        var dept = directory.department(key);
        String type = String.valueOf(dept.DeptTypeName()).trim();
        boolean clinical="Lâm sàng".equalsIgnoreCase(type), emergency="Cấp cứu".equalsIgnoreCase(type);
        boolean paraclinical="Cận lâm sàng".equalsIgnoreCase(type);
        String name=dept.DeptName().toLowerCase(Locale.ROOT);
        boolean lab=name.contains("xét") && name.contains("nghiệm"), imaging=name.contains("chẩn") && name.contains("hình");
        model.addAttribute("dept",dept);
        model.addAttribute("clinical",clinical); model.addAttribute("emergency",emergency);
        model.addAttribute("paraclinical",paraclinical); model.addAttribute("lab",lab); model.addAttribute("imaging",imaging);
        model.addAttribute("heroBg",clinical ? "linear-gradient(135deg, #0d6efd, #3d8bfd)" : emergency ? "linear-gradient(135deg, #dc3545, #ff6b6b)" : "linear-gradient(135deg, #198754, #20c997)");
        model.addAttribute("primaryIcon",clinical ? "fa-stethoscope" : emergency ? "fa-ambulance" : "fa-microscope");
        model.addAttribute("badgeClass",clinical ? "bg-primary" : emergency ? "bg-danger" : "bg-success");
        model.addAttribute("cardClass",clinical ? "clinical-card" : emergency ? "emergency-card" : "paraclinical-card");
        model.addAttribute("iconBg",clinical ? "#e8f0ff" : emergency ? "#ffe8e8" : "#e8f7ef");
        model.addAttribute("iconColor",clinical ? "#0d6efd" : emergency ? "#dc3545" : "#198754");
        model.addAttribute("primaryBtn",clinical ? "btn-primary" : emergency ? "btn-danger" : "btn-success");
        model.addAttribute("hiddenClass",clinical || paraclinical ? "" : "d-none");
        model.addAttribute("doctors",directory.specialists(key));
        model.addAttribute("services",directory.prices(lab,imaging));
        model.addAttribute("serviceTitle",lab ? "Bảng giá xét nghiệm" : imaging ? "Bảng giá dịch vụ chẩn đoán" : "Dịch vụ y tế liên quan");
        return "Specialty/Details";
    }
}
