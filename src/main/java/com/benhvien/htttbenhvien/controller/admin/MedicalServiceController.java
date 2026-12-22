package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.service.ClinicalCatalogService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/MedicalService")
public class MedicalServiceController extends CatalogCrudController {
    private final ClinicalCatalogService clinical;

    public MedicalServiceController(CatalogStore store,ClinicalCatalogService clinical) {
        super(Catalog.SERVICE,store,"MedicalService");
        this.clinical=clinical;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,Model model) {
        var page=clinical.services(searchString);
        model.addAttribute("rows",page.rows());
        model.addAttribute("minPrice",page.minPrice());
        model.addAttribute("maxPrice",page.maxPrice());
        model.addAttribute("searchString",searchString);
        return view("Index");
    }

    @Override void details(String id,Model model) {
        model.addAttribute("usageCount",clinical.serviceUses(id));
    }
}
