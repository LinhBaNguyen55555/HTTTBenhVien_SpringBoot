package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.repository.StockRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/Medicine")
public class MedicineController extends StockCatalogController {
    public MedicineController(CatalogStore store,StockRepository repository) {
        super(Catalog.MEDICINE,"Medicine",store,repository);
    }

    @Override void details(String id,Model model) {
        super.details(id,model);
        model.addAttribute("usageCount",repository.medicineUses(id));
    }
}
