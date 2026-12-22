package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.catalog.CatalogStore;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/Department")
public class DepartmentController {
    private final JdbcClient db;
    private final CatalogStore store;
    private static final Catalog DEPARTMENT = Catalog.DEPARTMENT;
    private static final String VIEWS = "Areas/Admin/Department/";

    public DepartmentController(JdbcClient db,CatalogStore store) { this.db=db; this.store=store; }

    @GetMapping({"","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,
                 @RequestParam(required=false) Integer deptTypeId,Model model) {
        model.addAttribute("rows",db.sql("""
                SELECT d.*, t.DeptTypeName DeptTypeIDLabel, CASE t.DeptTypeName WHEN N'Lâm sàng' THEN 'badge-primary'
                    WHEN N'Cận lâm sàng' THEN 'badge-success' WHEN N'Hỗ trợ' THEN 'badge-warning' ELSE 'badge-secondary' END badge,
                    (SELECT COUNT(*) FROM dbo.Employees e WHERE e.DeptID=d.DeptID) employeeCount,
                    (SELECT COUNT(*) FROM dbo.Rooms r WHERE r.DeptID=d.DeptID) roomCount FROM dbo.Departments d
                LEFT JOIN dbo.DeptTypes t ON t.DeptTypeID=d.DeptTypeID
                WHERE (:q='' OR CHARINDEX(:q,d.DeptName)>0)
                  AND (:typeId IS NULL OR d.DeptTypeID=:typeId)
                ORDER BY d.DeptID
                """).param("q",searchString).param("typeId",deptTypeId).query().listOfRows());
        model.addAttribute("searchString",searchString);
        model.addAttribute("deptTypeId",deptTypeId);
        model.addAttribute("types",store.options(DEPARTMENT).get("DeptTypeID"));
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
        model.addAttribute("employees",db.sql("SELECT TOP (10) FullName,JobTitle,Specialty FROM dbo.Employees WHERE DeptID=? ORDER BY EmpID").param(key).query().listOfRows());
        model.addAttribute("rooms",db.sql("SELECT r.RoomNumber,t.RoomTypeName FROM dbo.Rooms r LEFT JOIN dbo.RoomTypes t ON t.RoomTypeID=r.RoomTypeID WHERE r.DeptID=? ORDER BY r.RoomID").param(key).query().listOfRows());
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
            store.save(DEPARTMENT,id,values.get("version"),values,null,false);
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
