package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.service.StockCatalogService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/MedicalSupply")
public class MedicalSupplyController extends StockCatalogController {
    public MedicalSupplyController(CatalogStore store,StockCatalogService inventory) {
        super(Catalog.SUPPLY,"MedicalSupply",store,inventory);
    }
}
