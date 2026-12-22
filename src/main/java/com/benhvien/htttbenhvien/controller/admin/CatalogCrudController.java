package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.catalog.CatalogStore;
import com.benhvien.htttbenhvien.dto.request.CatalogSaveRequest;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

abstract class CatalogCrudController {
    private final Catalog catalog;
    private final CatalogStore store;
    private final String screen;

    CatalogCrudController(Catalog catalog,CatalogStore store,String screen) {
        this.catalog=catalog;
        this.store=store;
        this.screen=screen;
    }

    String view(String action) { return "Areas/Admin/"+screen+"/"+action; }

    void details(String id,Model model) {}

    @GetMapping("/Create")
    String create(Model model) {
        model.addAttribute("row",Map.of());
        model.addAttribute("options",store.options(catalog));
        return view("Create");
    }

    @GetMapping({"/{action:Details|Edit|Delete}","/{action:Details|Edit|Delete}/{key}"})
    String show(@PathVariable String action,@PathVariable(required=false) Integer key,
                @RequestParam(required=false) Integer id,Model model) {
        Integer selected=key!=null?key:id;
        if(selected==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String value=selected.toString();
        var row=store.get(catalog,value);
        model.addAttribute("row",row);
        model.addAttribute("version",store.version(catalog,row));
        if(action.equals("Edit")) model.addAttribute("options",store.options(catalog));
        else details(value,model);
        return view(action);
    }

    @PostMapping({"/{action:Create|Edit|Delete}","/{action:Edit|Delete}/{key}"})
    String submit(@PathVariable String action,@PathVariable(required=false) Integer key,@RequestParam Map<String,String> form,
                  @RequestParam(name="ImageFile",required=false) MultipartFile image,
                  @RequestParam(name="AvatarUpload",required=false) MultipartFile avatar,
                  Model model,RedirectAttributes flash) {
        String id=action.equals("Create")?null:form.getOrDefault(catalog.key,form.get("id"));
        if(!action.equals("Create") && (id==null || key!=null && !key.toString().equals(id)))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String redirect="redirect:/Admin/"+screen+"/Index";
        try {
            if(action.equals("Delete")) store.delete(catalog,id,form.get("version"));
            else store.save(catalog, CatalogSaveRequest.from(catalog, id, form.get("version"), form,
                    Boolean.parseBoolean(form.get("RemoveAvatar"))), catalog == Catalog.EMPLOYEE ? avatar : image);
        } catch (IllegalArgumentException|DataIntegrityViolationException ex) {
            String message=ex instanceof IllegalArgumentException?ex.getMessage():"Dữ liệu không hợp lệ hoặc đang được sử dụng.";
            if(action.equals("Delete")) {
                flash.addFlashAttribute("error",message);
                return redirect;
            }
            model.addAttribute("options",store.options(catalog));
            model.addAttribute("row",form);
            model.addAttribute("version",form.get("version"));
            model.addAttribute("error",message);
            return view(action);
        }
        String verb=switch(action){case "Create" -> "Thêm"; case "Edit" -> "Cập nhật"; default -> "Xóa";};
        flash.addFlashAttribute("success",verb+" "+catalog.label.toLowerCase(Locale.ROOT)+" thành công!");
        return redirect;
    }
}
