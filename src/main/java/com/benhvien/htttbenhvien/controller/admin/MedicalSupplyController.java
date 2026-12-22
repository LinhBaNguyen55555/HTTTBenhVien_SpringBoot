package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.repository.StockRepository;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/MedicalSupply")
public class MedicalSupplyController extends StockCatalogController {
    public MedicalSupplyController(CatalogStore store,StockRepository repository) {
        super(Catalog.SUPPLY,"MedicalSupply",store,repository);
    }
}
