package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/Bed")
public class BedController extends CatalogCrudController {
    private final JdbcClient db;

    public BedController(CatalogStore store,JdbcClient db) {
        super(Catalog.BED,store,"Bed");
        this.db=db;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,Model model) {
        var rows=db.sql("""
            SELECT b.*,r.RoomNumber,d.DeptName
            FROM dbo.Beds b LEFT JOIN dbo.Rooms r ON b.RoomID=r.RoomID LEFT JOIN dbo.Departments d ON r.DeptID=d.DeptID
            WHERE :q='' OR CHARINDEX(:q,b.BedNumber)>0 ORDER BY b.BedID
            """).param("q",searchString).query().listOfRows();
        model.addAttribute("rows",rows);
        model.addAttribute("searchString",searchString);
        model.addAttribute("occupied",rows.stream().filter(b->Boolean.TRUE.equals(b.get("IsOccupied"))).count());
        return view("Index");
    }

    @Override void details(String id,Model model) {
        model.addAllAttributes(db.sql("SELECT r.RoomNumber,d.DeptName FROM dbo.Beds b LEFT JOIN dbo.Rooms r ON b.RoomID=r.RoomID LEFT JOIN dbo.Departments d ON r.DeptID=d.DeptID WHERE b.BedID=?").param(id).query().singleRow());
    }
}
