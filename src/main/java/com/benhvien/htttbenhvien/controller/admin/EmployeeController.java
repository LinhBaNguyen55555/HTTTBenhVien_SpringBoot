package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.catalog.CatalogStore;
import com.benhvien.htttbenhvien.service.FacilityService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/Employee")
public class EmployeeController extends CatalogCrudController {
    private final FacilityService facilities;

    public EmployeeController(CatalogStore store, FacilityService facilities) {
        super(Catalog.EMPLOYEE,store,"Employee");
        this.facilities=facilities;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,Model model) {
        var page=facilities.employees(searchString);
        model.addAttribute("rows",page.rows());
        model.addAttribute("doctorCount",page.doctorCount());
        model.addAttribute("nurseCount",page.nurseCount());
        model.addAttribute("searchString",searchString);
        return view("Index");
    }
}
