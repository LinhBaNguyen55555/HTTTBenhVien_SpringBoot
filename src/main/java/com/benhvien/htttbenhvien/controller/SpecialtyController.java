package com.benhvien.htttbenhvien.controller;

import java.util.List;
import java.util.Map;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SitePage
public class SpecialtyController {
    private static final String DEPARTMENTS = """
            SELECT d.DeptID,d.DeptName,d.Location,t.DeptTypeName FROM dbo.Departments d
            LEFT JOIN dbo.DeptTypes t ON t.DeptTypeID=d.DeptTypeID
            """;
    private final JdbcClient db;
    SpecialtyController(JdbcClient db) { this.db = db; }

    private List<Map<String,Object>> group(String type, List<String> icons) {
        var rows = db.sql(DEPARTMENTS + " WHERE TRIM(t.DeptTypeName)=:type ORDER BY d.DeptName")
                .param("type",type).query().listOfRows();
        for (int i=0;i<rows.size();i++) rows.get(i).put("icon",icons.get(i%icons.size()));
        return rows;
    }

    @GetMapping({"/Specialty","/Specialty/Index"})
    String index(Model model) {
        model.addAttribute("clinical",group("Lâm sàng",List.of("fa-heartbeat","fa-brain","fa-bone","fa-baby","fa-heart","fa-user-md","fa-ambulance","fa-procedures")));
        model.addAttribute("paraclinical",group("Cận lâm sàng",List.of("fa-flask","fa-x-ray","fa-pills","fa-diagnoses")));
        model.addAttribute("emergency",group("Cấp cứu",List.of("fa-ambulance")));
        return "Specialty/Index";
    }

    @GetMapping({"/Specialty/Details","/Specialty/Details/{pathId}"})
    String details(@RequestParam(required=false) Integer id,@PathVariable(required=false) Integer pathId,Model model) {
        int key = pathId != null ? pathId : id != null ? id : 0;
        var rows=db.sql(DEPARTMENTS+" WHERE d.DeptID=:id").param("id",key).query().listOfRows();
        if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var dept=rows.getFirst();
        String type=String.valueOf(dept.get("DeptTypeName")).trim();
        boolean clinical="Lâm sàng".equalsIgnoreCase(type), emergency="Cấp cứu".equalsIgnoreCase(type);
        boolean paraclinical="Cận lâm sàng".equalsIgnoreCase(type);
        String name=dept.get("DeptName").toString().toLowerCase(Locale.ROOT);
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
        model.addAttribute("doctors",db.sql("""
                SELECT CASE WHEN e.JobTitle LIKE N'%Bác sĩ%' THEN e.EmpID END AS doctorId,
                       e.FullName,e.JobTitle,e.Specialty FROM dbo.Employees e WHERE DeptID=:id AND
                (JobTitle LIKE N'%Bác sĩ%' OR JobTitle LIKE N'%Dược%' OR JobTitle LIKE N'%Kỹ thuật%') ORDER BY FullName
                """).param("id",key).query().listOfRows());
        String filter=lab ? " WHERE ServiceName LIKE N'%Xét nghiệm%'" : imaging ? """
                 WHERE ServiceName LIKE N'%Siêu âm%' OR ServiceName LIKE N'%X-Quang%' OR ServiceName LIKE N'%Chụp CT%'
                 OR ServiceName LIKE N'%Chụp MRI%' OR ServiceName LIKE N'%Nội soi%' OR ServiceName LIKE N'%Điện Tâm%' OR ServiceName LIKE N'%Điện Não%'
                """ : "";
        model.addAttribute("services",db.sql("SELECT ServiceName,Description,BasePrice FROM dbo.MedicalServices "+filter+" ORDER BY ServiceName").query().listOfRows());
        model.addAttribute("serviceTitle",lab ? "Bảng giá xét nghiệm" : imaging ? "Bảng giá dịch vụ chẩn đoán" : "Dịch vụ y tế liên quan");
        return "Specialty/Details";
    }
}
