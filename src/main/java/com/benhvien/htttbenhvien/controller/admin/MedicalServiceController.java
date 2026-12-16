package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/MedicalService")
public class MedicalServiceController extends CatalogCrudController {
    private final JdbcClient db;

    public MedicalServiceController(CatalogStore store,JdbcClient db) {
        super(Catalog.SERVICE,store,"MedicalService");
        this.db=db;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,Model model) {
        var rows=db.sql("""
            SELECT ServiceID,ServiceName,Description,BasePrice,MIN(BasePrice) OVER() minPrice,MAX(BasePrice) OVER() maxPrice
            FROM dbo.MedicalServices WHERE :q='' OR CHARINDEX(:q,ServiceName)>0 OR CHARINDEX(:q,Description)>0
            ORDER BY ServiceName,ServiceID
            """).param("q",searchString).query().listOfRows();
        model.addAttribute("rows",rows);
        model.addAttribute("minPrice",rows.isEmpty()?0:rows.getFirst().get("minPrice"));
        model.addAttribute("maxPrice",rows.isEmpty()?0:rows.getFirst().get("maxPrice"));
        model.addAttribute("searchString",searchString);
        return view("Index");
    }

    @Override void details(String id,Model model) {
        model.addAttribute("usageCount",db.sql("SELECT COUNT(*) FROM dbo.RecordServices WHERE ServiceID=?").param(id).query(Integer.class).single());
    }
}
