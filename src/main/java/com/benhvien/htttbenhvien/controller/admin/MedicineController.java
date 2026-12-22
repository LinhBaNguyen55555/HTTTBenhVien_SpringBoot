package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.service.StockCatalogService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/Medicine")
public class MedicineController extends StockCatalogController {
    public MedicineController(CatalogStore store,StockCatalogService inventory) {
        super(Catalog.MEDICINE,"Medicine",store,inventory);
    }

    @Override void details(String id,Model model) {
        super.details(id,model);
        model.addAttribute("usageCount",inventory.medicineUses(id));
    }
}
