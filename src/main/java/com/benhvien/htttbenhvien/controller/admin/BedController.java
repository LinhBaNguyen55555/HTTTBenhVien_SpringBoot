package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.service.FacilityService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/Bed")
public class BedController extends CatalogCrudController {
    private final FacilityService facilities;

    public BedController(CatalogStore store,FacilityService facilities) {
        super(Catalog.BED,store,"Bed");
        this.facilities=facilities;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,
                 @RequestParam(required=false) Integer deptId,
                 @RequestParam(required=false) Integer roomId,
                 @RequestParam(defaultValue="") String status,Model model) {
        var page=facilities.beds(searchString, deptId, roomId, status);
        model.addAttribute("rows",page.rows());
        model.addAttribute("searchString",searchString);
        model.addAttribute("deptId",deptId);
        model.addAttribute("roomId",roomId);
        model.addAttribute("status",status);
        model.addAttribute("departments",page.departments());
        model.addAttribute("rooms",page.rooms());
        model.addAttribute("occupied",page.occupied());
        return view("Index");
    }

    @PostMapping("/ToggleOccupied")
    String toggleOccupied(@RequestParam int bedId,RedirectAttributes flash) {
        var updated = facilities.toggleOccupied(bedId);
        boolean nowUsed=Boolean.TRUE.equals(updated.IsOccupied());
        flash.addFlashAttribute("success","Đã chuyển giường "+updated.BedNumber()+" sang trạng thái: "+(nowUsed?"Có bệnh nhân":"Trống")+".");
        return "redirect:/Admin/Bed/Index";
    }

    @Override void details(String id,Model model) {
        var location = facilities.bedLocation(id);
        model.addAttribute("RoomNumber",location.RoomNumber());
        model.addAttribute("DeptName",location.DeptName());
    }
}
