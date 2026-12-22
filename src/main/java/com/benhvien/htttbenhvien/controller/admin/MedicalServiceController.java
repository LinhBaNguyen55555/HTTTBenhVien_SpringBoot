package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.repository.ClinicalCatalogRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/MedicalService")
public class MedicalServiceController extends CatalogCrudController {
    private final ClinicalCatalogRepository repository;

    public MedicalServiceController(CatalogStore store,ClinicalCatalogRepository repository) {
        super(Catalog.SERVICE,store,"MedicalService");
        this.repository=repository;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,Model model) {
        var rows=repository.services(searchString);
        model.addAttribute("rows",rows);
        model.addAttribute("minPrice",rows.isEmpty()?0:rows.getFirst().minPrice());
        model.addAttribute("maxPrice",rows.isEmpty()?0:rows.getFirst().maxPrice());
        model.addAttribute("searchString",searchString);
        return view("Index");
    }

    @Override void details(String id,Model model) {
        model.addAttribute("usageCount",repository.serviceUses(id));
    }
}
