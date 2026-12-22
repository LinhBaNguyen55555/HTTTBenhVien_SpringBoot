package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.dto.request.CatalogSaveRequest;
import com.benhvien.htttbenhvien.dto.response.IcdRow;
import com.benhvien.htttbenhvien.repository.ClinicalCatalogRepository;
import com.benhvien.htttbenhvien.service.DoctorVisitService;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/IcdDictionary")
public class IcdDictionaryController {
    private static final String VIEWS="Areas/Admin/IcdDictionary/";
    private static final String INDEX="redirect:/Admin/IcdDictionary/Index";
    private final ClinicalCatalogRepository repository;
    private final CatalogStore store;
    public IcdDictionaryController(ClinicalCatalogRepository repository,CatalogStore store) {this.repository=repository;this.store=store;}

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,@RequestParam(defaultValue="") String chapterFilter,Model model) {
        var rows=repository.icdEntries(searchString, chapterFilter);
        var entries = rows.stream().map(row -> new IcdRow(
                (String) row.get("ICD_Code"), (String) row.get("DiseaseName"),
                (String) row.get("Chapter"), (Boolean) row.get("IsActive"),
                store.version(Catalog.ICD, row))).toList();
        model.addAttribute("rows",entries);
        model.addAttribute("chapters",repository.chapters());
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
        return repository.icdUses(code);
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
            store.save(Catalog.ICD, CatalogSaveRequest.from(Catalog.ICD, id, version, fields, false), null);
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
