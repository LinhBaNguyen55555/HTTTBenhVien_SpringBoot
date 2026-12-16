package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/MedicalSupply")
public class MedicalSupplyController extends StockCatalogController {
    public MedicalSupplyController(CatalogStore store,JdbcClient db) {
        super(Catalog.SUPPLY,"MedicalSupply",store,db);
    }
}
