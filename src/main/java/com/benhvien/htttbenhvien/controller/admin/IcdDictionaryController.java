package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.service.DoctorVisitService;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/IcdDictionary")
public class IcdDictionaryController {
    private static final String VIEWS="Areas/Admin/IcdDictionary/";
    private static final String INDEX="redirect:/Admin/IcdDictionary/Index";
    private final JdbcClient db;
    private final CatalogStore store;
    public IcdDictionaryController(JdbcClient db,CatalogStore store) {this.db=db;this.store=store;}

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,@RequestParam(defaultValue="") String chapterFilter,Model model) {
        var rows=db.sql("""
            SELECT * FROM dbo.ICD_Dictionary WHERE (:q='' OR CHARINDEX(:q,ICD_Code)>0 OR CHARINDEX(:q,DiseaseName)>0)
              AND (:chapter='' OR Chapter=:chapter) ORDER BY ICD_Code
            """).param("q",searchString).param("chapter",chapterFilter).query().listOfRows();
        var entries=new ArrayList<Map<String,Object>>(rows.size());
        for (var row:rows) {
            var item=new HashMap<>(row);
            item.put("version",store.version(Catalog.ICD,row));
            entries.add(item);
        }
        model.addAttribute("rows",entries);
        model.addAttribute("chapters",db.sql("SELECT DISTINCT Chapter FROM dbo.ICD_Dictionary WHERE Chapter IS NOT NULL ORDER BY Chapter").query(String.class).list());
        model.addAttribute("searchString",searchString);
        model.addAttribute("chapterFilter",chapterFilter);
        return VIEWS+"Index";
    }

    @GetMapping("/Create")
    String create(Model model) {
        model.addAttribute("row",Map.of("IsActive",true));
        return VIEWS+"Create";
    }

    @GetMapping({"/{page:Edit|Delete}","/{page:Edit|Delete}/{code}"})
    String page(@PathVariable String page,@PathVariable(required=false) String code,@RequestParam(required=false) String id,Model model) {
        String key=key(code,id);
        var row=store.get(Catalog.ICD,key);
        model.addAttribute("row",row);
        model.addAttribute("version",store.version(Catalog.ICD,row));
        if(page.equals("Delete")) model.addAttribute("used",uses(key));
        return VIEWS+page;
    }

    private int uses(String code) {
        return db.sql("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE ICD_Code=?").param(code).query(Integer.class).single();
    }

    private String key(String path,String posted) {
        if(path!=null && posted!=null && !path.equals(posted)) throw DoctorVisitService.missing();
        String key=path!=null?path:posted;
        if(key==null || key.isBlank()) throw DoctorVisitService.missing();
        return key;
    }

    private String version(String key,String version) {
        return version!=null?version:store.version(Catalog.ICD,store.get(Catalog.ICD,key));
    }

    @PostMapping({"/{page:Create|Edit}","/Edit/{code}"})
    String save(@PathVariable(required=false) String page,@PathVariable(required=false) String code,
                @RequestParam Map<String,String> form,Model model,RedirectAttributes flash) {
        boolean edit=!"Create".equals(page);
        String id=edit?key(code!=null?code:form.get("id"),form.get("IcdCode")):null;
        var fields=new HashMap<>(form);
        fields.put("ICD_Code",form.get("IcdCode"));
        String version=edit?version(id,form.get("version")):null;
        try {
            store.save(Catalog.ICD,id,version,fields,null,false);
            flash.addFlashAttribute("success",edit?"Cập nhật mã bệnh thành công!":"Thêm mã bệnh mới thành công!");
            return INDEX;
        } catch (IllegalArgumentException|DataIntegrityViolationException ex) {
            model.addAttribute("error",ex instanceof DuplicateKeyException?"Mã bệnh này đã tồn tại trong hệ thống.":
                    ex instanceof IllegalArgumentException?ex.getMessage():"Vui lòng kiểm tra lại thông tin mã bệnh.");
            model.addAttribute("row",fields);
            model.addAttribute("version",version);
            return VIEWS+(edit?"Edit":"Create");
        }
    }

    @PostMapping({"/ToggleStatus","/ToggleStatus/{code}"})
    String toggle(@PathVariable(required=false) String code,@RequestParam(required=false) String id,
                  @RequestParam(required=false) String version,RedirectAttributes flash) {
        String key=key(code,id);
        store.toggleIcd(key,version(key,version));
        boolean active=Boolean.TRUE.equals(store.get(Catalog.ICD,key).get("IsActive"));
        flash.addFlashAttribute("success",(active?"Đã kích hoạt mã bệnh ":"Đã vô hiệu hóa mã bệnh ")+key+".");
        return INDEX;
    }

    @PostMapping({"/Delete","/Delete/{code}"})
    String delete(@PathVariable(required=false) String code,@RequestParam Map<String,String> form,RedirectAttributes flash) {
        String key=key(code!=null?code:form.get("id"),form.get("IcdCode"));
        try {
            if(uses(key)>0) throw new IllegalArgumentException("Mã bệnh đang được sử dụng trong hồ sơ bệnh án.");
            store.delete(Catalog.ICD,key,version(key,form.get("version")));
            flash.addFlashAttribute("success","Xóa mã bệnh thành công!");
        } catch (IllegalArgumentException|DataIntegrityViolationException ex) {
            flash.addFlashAttribute("error","Không thể xóa mã bệnh đang được sử dụng trong hồ sơ bệnh án.");
        }
        return INDEX;
    }
}
