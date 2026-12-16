package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/Medicine")
public class MedicineController extends StockCatalogController {
    public MedicineController(CatalogStore store,JdbcClient db) {
        super(Catalog.MEDICINE,"Medicine",store,db);
    }

    @Override void details(String id,Model model) {
        super.details(id,model);
        model.addAttribute("usageCount",db.sql("SELECT COUNT(*) FROM dbo.PrescriptionDetails WHERE MedicineID=?").param(id).query(Integer.class).single());
    }
}
