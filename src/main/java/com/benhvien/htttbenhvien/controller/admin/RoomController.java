package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/Room")
public class RoomController extends CatalogCrudController {
    private final JdbcClient db;

    public RoomController(CatalogStore store,JdbcClient db) {
        super(Catalog.ROOM,store,"Room");
        this.db=db;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,Model model) {
        var rows=db.sql("""
            SELECT r.RoomID,r.RoomNumber,d.DeptName,t.RoomTypeName
            FROM dbo.Rooms r LEFT JOIN dbo.Departments d ON r.DeptID=d.DeptID LEFT JOIN dbo.RoomTypes t ON r.RoomTypeID=t.RoomTypeID
            WHERE :q='' OR CHARINDEX(:q,r.RoomNumber)>0 ORDER BY r.RoomID
            """).param("q",searchString).query().listOfRows();
        model.addAttribute("rows",rows);
        model.addAttribute("searchString",searchString);
        return view("Index");
    }

    @Override void details(String id,Model model) {
        model.addAttribute("beds",db.sql("SELECT COUNT(*) FROM dbo.Beds WHERE RoomID=?").param(id).query(Integer.class).single());
    }
}
