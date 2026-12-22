package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/Bed")
public class BedController extends CatalogCrudController {
    private final JdbcClient db;
    private final CatalogStore store;

    public BedController(CatalogStore store,JdbcClient db) {
        super(Catalog.BED,store,"Bed");
        this.db=db;
        this.store=store;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,
                 @RequestParam(required=false) Integer deptId,
                 @RequestParam(required=false) Integer roomId,
                 @RequestParam(defaultValue="") String status,Model model) {
        var rows=db.sql("""
            SELECT b.*,r.RoomNumber,d.DeptName
            FROM dbo.Beds b LEFT JOIN dbo.Rooms r ON b.RoomID=r.RoomID LEFT JOIN dbo.Departments d ON r.DeptID=d.DeptID
            WHERE (:q='' OR CHARINDEX(:q,b.BedNumber)>0)
              AND (:deptId IS NULL OR r.DeptID=:deptId)
              AND (:roomId IS NULL OR b.RoomID=:roomId)
              AND (:status='' OR (:status='occupied' AND COALESCE(b.IsOccupied,0)=1) OR (:status='empty' AND COALESCE(b.IsOccupied,0)=0))
            ORDER BY b.BedID
            """).param("q",searchString).param("deptId",deptId).param("roomId",roomId).param("status",status).query().listOfRows();
        model.addAttribute("rows",rows);
        model.addAttribute("searchString",searchString);
        model.addAttribute("deptId",deptId);
        model.addAttribute("roomId",roomId);
        model.addAttribute("status",status);
        model.addAttribute("departments",store.options(Catalog.ROOM).get("DeptID"));
        model.addAttribute("rooms",store.options(Catalog.BED).get("RoomID"));
        model.addAttribute("occupied",rows.stream().filter(b->Boolean.TRUE.equals(b.get("IsOccupied"))).count());
        return view("Index");
    }

    @PostMapping("/ToggleOccupied")
    String toggleOccupied(@RequestParam int bedId,RedirectAttributes flash) {
        var updated=db.sql("""
            UPDATE dbo.Beds SET IsOccupied = CASE WHEN COALESCE(IsOccupied,0)=1 THEN 0 ELSE 1 END
            OUTPUT inserted.BedNumber, inserted.IsOccupied
            WHERE BedID=?
            """).param(bedId).query().listOfRows().stream().findFirst()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        boolean nowUsed=Boolean.TRUE.equals(updated.get("IsOccupied"));
        flash.addFlashAttribute("success","Đã chuyển giường "+updated.get("BedNumber")+" sang trạng thái: "+(nowUsed?"Có bệnh nhân":"Trống")+".");
        return "redirect:/Admin/Bed/Index";
    }

    @Override void details(String id,Model model) {
        model.addAllAttributes(db.sql("SELECT r.RoomNumber,d.DeptName FROM dbo.Beds b LEFT JOIN dbo.Rooms r ON b.RoomID=r.RoomID LEFT JOIN dbo.Departments d ON r.DeptID=d.DeptID WHERE b.BedID=?").param(id).query().singleRow());
    }
}
