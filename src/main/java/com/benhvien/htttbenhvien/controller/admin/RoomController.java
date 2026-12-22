package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.repository.FacilityRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/Room")
public class RoomController extends CatalogCrudController {
    private final FacilityRepository repository;
    private final CatalogStore store;

    public RoomController(CatalogStore store,FacilityRepository repository) {
        super(Catalog.ROOM,store,"Room");
        this.repository=repository;
        this.store=store;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,
                 @RequestParam(required=false) Integer deptId,
                 @RequestParam(required=false) Integer roomTypeId,Model model) {
        var rows=repository.rooms(searchString, deptId, roomTypeId);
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
        var bedList=repository.roomBeds(id);
        model.addAttribute("bedList",bedList);
        model.addAttribute("beds",bedList.size());
    }
}
