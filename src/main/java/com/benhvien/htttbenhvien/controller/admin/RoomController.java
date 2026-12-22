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
    private final CatalogStore store;

    public RoomController(CatalogStore store,JdbcClient db) {
        super(Catalog.ROOM,store,"Room");
        this.db=db;
        this.store=store;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,
                 @RequestParam(required=false) Integer deptId,
                 @RequestParam(required=false) Integer roomTypeId,Model model) {
        var rows=db.sql("""
            SELECT r.RoomID,r.RoomNumber,d.DeptName,t.RoomTypeName,
                   (SELECT COUNT(*) FROM dbo.Beds b WHERE b.RoomID=r.RoomID) bedCount,
                   (SELECT COUNT(*) FROM dbo.Beds b WHERE b.RoomID=r.RoomID AND b.IsOccupied=1) occupiedCount
            FROM dbo.Rooms r LEFT JOIN dbo.Departments d ON r.DeptID=d.DeptID LEFT JOIN dbo.RoomTypes t ON r.RoomTypeID=t.RoomTypeID
            WHERE (:q='' OR CHARINDEX(:q,r.RoomNumber)>0)
              AND (:deptId IS NULL OR r.DeptID=:deptId)
              AND (:roomTypeId IS NULL OR r.RoomTypeID=:roomTypeId)
            ORDER BY r.RoomID
            """).param("q",searchString).param("deptId",deptId).param("roomTypeId",roomTypeId).query().listOfRows();
        var options=store.options(Catalog.ROOM);
        model.addAttribute("rows",rows);
        model.addAttribute("searchString",searchString);
        model.addAttribute("deptId",deptId);
        model.addAttribute("roomTypeId",roomTypeId);
        model.addAttribute("departments",options.get("DeptID"));
        model.addAttribute("roomTypes",options.get("RoomTypeID"));
        return view("Index");
    }

    @Override void details(String id,Model model) {
        var bedList=db.sql("SELECT BedID,BedNumber,PricePerDay,IsOccupied FROM dbo.Beds WHERE RoomID=? ORDER BY BedNumber,BedID")
                .param(id).query().listOfRows();
        model.addAttribute("bedList",bedList);
        model.addAttribute("beds",bedList.size());
    }
}
