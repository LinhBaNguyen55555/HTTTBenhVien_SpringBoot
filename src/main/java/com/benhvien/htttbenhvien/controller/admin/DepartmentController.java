package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.catalog.CatalogStore;
import com.benhvien.htttbenhvien.dto.request.CatalogSaveRequest;
import com.benhvien.htttbenhvien.service.FacilityService;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/Department")
public class DepartmentController {
    private final FacilityService facilities;
    private final CatalogStore store;
    private static final Catalog DEPARTMENT = Catalog.DEPARTMENT;
    private static final String VIEWS = "Areas/Admin/Department/";

    public DepartmentController(FacilityService facilities,CatalogStore store) { this.facilities=facilities; this.store=store; }

    @GetMapping({"","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,
                 @RequestParam(required=false) Integer deptTypeId,Model model) {
        var page = facilities.departments(searchString, deptTypeId);
        model.addAttribute("rows",page.rows());
        model.addAttribute("searchString",searchString);
        model.addAttribute("deptTypeId",deptTypeId);
        model.addAttribute("types",page.types());
        return VIEWS+"Index";
    }

    private String id(Integer path,Integer query) {
        Integer id=path==null?query:path;
        if(id==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return id.toString();
    }

    private Map<String,Object> load(String id, Model model) {
        var row=store.get(DEPARTMENT,id);
        model.addAttribute("row",row);
        model.addAttribute("version",store.version(DEPARTMENT,row));
        return row;
    }

    @GetMapping("/Create")
    String create(Model model) {
        model.addAttribute("row",Map.of());
        return form("Create",model);
    }

    private String form(String action,Model model) {
        model.addAttribute("types",store.options(DEPARTMENT).get("DeptTypeID"));
        return VIEWS+action;
    }

    @GetMapping({"/Edit","/Edit/{departmentId}"})
    String edit(@PathVariable(required=false) Integer departmentId,@RequestParam(required=false) Integer id,Model model) {
        load(id(departmentId,id),model);
        return form("Edit",model);
    }

    @GetMapping({"/Details","/Details/{departmentId}"})
    String details(@PathVariable(required=false) Integer departmentId,@RequestParam(required=false) Integer id,Model model) {
        String key=id(departmentId,id);
        load(key,model);
        var contents = facilities.contents(key);
        model.addAttribute("employees",contents.employees());
        model.addAttribute("rooms",contents.rooms());
        return VIEWS+"Details";
    }

    @PostMapping("/Create")
    String add(@RequestParam Map<String,String> values,Model model,RedirectAttributes flash) {
        return save(null,values,model,flash);
    }

    @PostMapping({"/Edit","/Edit/{departmentId}"})
    String update(@PathVariable(required=false) Integer departmentId,@RequestParam("DeptID") int id,@RequestParam Map<String,String> values,Model model,RedirectAttributes flash) {
        if(departmentId!=null && departmentId!=id) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return save(String.valueOf(id),values,model,flash);
    }

    private String save(String id,Map<String,String> values,Model model,RedirectAttributes flash) {
        try {
            store.save(DEPARTMENT, CatalogSaveRequest.from(DEPARTMENT, id, values.get("version"), values, false), null);
            flash.addFlashAttribute("success",id==null?"Thêm khoa mới thành công!":"Cập nhật khoa thành công!");
            return "redirect:/Admin/Department/Index";
        } catch (DataIntegrityViolationException | IllegalArgumentException ex) {
            model.addAttribute("error",ex instanceof IllegalArgumentException ? ex.getMessage() : "Thông tin loại khoa không hợp lệ.");
            model.addAttribute("row",values);
            model.addAttribute("version",values.get("version"));
            return form(id==null?"Create":"Edit",model);
        }
    }

    @GetMapping({"/Delete","/Delete/{departmentId}"})
    String confirm(@PathVariable(required=false) Integer departmentId,@RequestParam(required=false) Integer id,Model model) {
        load(id(departmentId,id),model);
        return VIEWS+"Delete";
    }

    @PostMapping({"/Delete","/Delete/{departmentId}"})
    String delete(@PathVariable(required=false) Integer departmentId,@RequestParam("DeptID") int id,@RequestParam String version,RedirectAttributes flash) {
        if(departmentId!=null && departmentId!=id) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        try { store.delete(DEPARTMENT,String.valueOf(id),version); }
        catch (DataIntegrityViolationException | IllegalArgumentException ex) {
            flash.addFlashAttribute("error",ex instanceof IllegalArgumentException ? ex.getMessage() : "Khoa đang được sử dụng, không thể xóa.");
            return "redirect:/Admin/Department/Delete/"+id;
        }
        flash.addFlashAttribute("success","Xóa khoa thành công!");
        return "redirect:/Admin/Department/Index";
    }
}
