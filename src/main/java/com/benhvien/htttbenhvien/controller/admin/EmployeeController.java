package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.catalog.CatalogStore;
import com.benhvien.htttbenhvien.repository.FacilityRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/Employee")
public class EmployeeController extends CatalogCrudController {
    private final FacilityRepository repository;

    public EmployeeController(CatalogStore store, FacilityRepository repository) {
        super(Catalog.EMPLOYEE,store,"Employee");
        this.repository=repository;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,Model model) {
        var rows=repository.employees(searchString);
        model.addAttribute("rows",rows);
        model.addAttribute("doctorCount",rows.isEmpty()?0:rows.getFirst().doctorCount());
        model.addAttribute("nurseCount",rows.isEmpty()?0:rows.getFirst().nurseCount());
        model.addAttribute("searchString",searchString);
        return view("Index");
    }
}
