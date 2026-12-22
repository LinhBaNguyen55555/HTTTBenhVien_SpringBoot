package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.repository.FacilityRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/Bed")
public class BedController extends CatalogCrudController {
    private final FacilityRepository repository;
    private final CatalogStore store;

    public BedController(CatalogStore store,FacilityRepository repository) {
        super(Catalog.BED,store,"Bed");
        this.repository=repository;
        this.store=store;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,
                 @RequestParam(required=false) Integer deptId,
                 @RequestParam(required=false) Integer roomId,
                 @RequestParam(defaultValue="") String status,Model model) {
        var rows=repository.beds(searchString, deptId, roomId, status);
        model.addAttribute("rows",rows);
        model.addAttribute("searchString",searchString);
        model.addAttribute("deptId",deptId);
        model.addAttribute("roomId",roomId);
        model.addAttribute("status",status);
        model.addAttribute("departments",store.options(Catalog.ROOM).get("DeptID"));
        model.addAttribute("rooms",store.options(Catalog.BED).get("RoomID"));
        model.addAttribute("occupied",rows.stream().filter(b->Boolean.TRUE.equals(b.IsOccupied())).count());
        return view("Index");
    }

    @PostMapping("/ToggleOccupied")
    String toggleOccupied(@RequestParam int bedId,RedirectAttributes flash) {
        var updated=repository.toggleOccupied(bedId).stream().findFirst()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        boolean nowUsed=Boolean.TRUE.equals(updated.IsOccupied());
        flash.addFlashAttribute("success","Đã chuyển giường "+updated.BedNumber()+" sang trạng thái: "+(nowUsed?"Có bệnh nhân":"Trống")+".");
        return "redirect:/Admin/Bed/Index";
    }

    @Override void details(String id,Model model) {
        model.addAllAttributes(repository.bedLocation(id));
    }
}
