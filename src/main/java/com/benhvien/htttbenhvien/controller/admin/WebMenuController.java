package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.WebMenuRequest;
import com.benhvien.htttbenhvien.service.WebMenuService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/WebMenu")
public class WebMenuController {
    private static final String VIEWS="Areas/Admin/WebMenu/";
    private static final String INDEX="redirect:/Admin/WebMenu/Index";
    private final WebMenuService menus;

    public WebMenuController(WebMenuService menus) { this.menus=menus; }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,Model model) {
        model.addAttribute("rows",menus.list(searchString));
        model.addAttribute("searchString",searchString);
        return VIEWS+"Index";
    }

    @GetMapping("/Create")
    String create(Model model) {
        model.addAttribute("row",Map.of("DisplayOrder",0));
        model.addAttribute("parents",menus.parents(null));
        return VIEWS+"Create";
    }

    @GetMapping({"/{action:Edit|Delete}","/{action:Edit|Delete}/{key}"})
    String show(@PathVariable String action,@PathVariable(required=false) Integer key,@RequestParam(required=false) Integer id,Model model) {
        Integer selected=key==null?id:key;
        if(selected==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        model.addAttribute("row",menus.get(selected));
        if(action.equals("Edit")) model.addAttribute("parents",menus.parents(selected));
        return VIEWS+action;
    }

    @PostMapping({"/{action:Edit|Create|Delete}","/{action:Edit|Delete}/{key}"})
    String submit(@PathVariable String action,@PathVariable(required=false) Integer key,@RequestParam(name="MenuId",required=false) Integer id,
                  @RequestParam Map<String,String> form,Model model,RedirectAttributes flash) {
        if(!action.equals("Create") && (id==null || key!=null && !key.equals(id))) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if(action.equals("Delete")) {
            try {menus.delete(id); flash.addFlashAttribute("success","Xóa menu thành công!");}
            catch(IllegalArgumentException ex){flash.addFlashAttribute("error",ex.getMessage());}
            return INDEX;
        }
        Integer selected=action.equals("Create")?null:id;
        try {menus.save(selected,WebMenuRequest.from(form));}
        catch(IllegalArgumentException ex) {
            model.addAttribute("row",form);
            model.addAttribute("parents",menus.parents(selected));
            model.addAttribute("error",ex.getMessage());
            return VIEWS+action;
        }
        flash.addFlashAttribute("success",selected==null?"Thêm menu mới thành công!":"Cập nhật menu thành công!");
        return INDEX;
    }
}
