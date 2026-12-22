package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.service.FacilityService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/Room")
public class RoomController extends CatalogCrudController {
    private final FacilityService facilities;

    public RoomController(CatalogStore store,FacilityService facilities) {
        super(Catalog.ROOM,store,"Room");
        this.facilities=facilities;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,
                 @RequestParam(required=false) Integer deptId,
                 @RequestParam(required=false) Integer roomTypeId,Model model) {
        var page=facilities.rooms(searchString, deptId, roomTypeId);
        model.addAttribute("rows",page.rows());
        model.addAttribute("searchString",searchString);
        model.addAttribute("deptId",deptId);
        model.addAttribute("roomTypeId",roomTypeId);
        model.addAttribute("departments",page.departments());
        model.addAttribute("roomTypes",page.roomTypes());
        return view("Index");
    }

    @Override void details(String id,Model model) {
        var bedList=facilities.roomBeds(id);
        model.addAttribute("bedList",bedList);
        model.addAttribute("beds",bedList.size());
    }
}
