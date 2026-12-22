package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.MedicalRecordRequest;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.service.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/MedicalRecord")
public class MedicalRecordController {
    private static final String INDEX="redirect:/Admin/MedicalRecord/Index";
    private static final String VIEWS="Areas/Admin/MedicalRecord/";
    private final MedicalRecordService records;
    public MedicalRecordController(MedicalRecordService records) {this.records=records;}

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,
                 @AuthenticationPrincipal HospitalPrincipal user,Model model) {
        var rows=records.find(searchString,user);
        String today=java.time.LocalDate.now().toString();
        model.addAttribute("rows",rows);
        model.addAttribute("doctorCount",rows.stream().map(r -> r.DoctorId()).distinct().count());
        model.addAttribute("todayCount",rows.stream().filter(r -> today.equals(r.VisitDate())).count());
        model.addAttribute("searchString",searchString);
        return VIEWS+"Index";
    }

    @GetMapping("/Create")
    String create(@AuthenticationPrincipal HospitalPrincipal user,Model model) {
        model.addAttribute("row",Map.of("VisitDate",java.time.LocalDate.now().toString()));
        model.addAllAttributes(records.options(user,null));
        return VIEWS+"Create";
    }

    @GetMapping({"/{page:Edit|Details|Delete}","/{page:Edit|Details|Delete}/{recordId}"})
    String page(@PathVariable String page,@PathVariable(required=false) Integer recordId,@RequestParam(required=false) Integer id,
                @AuthenticationPrincipal HospitalPrincipal user,Model model) {
        Integer key=recordId==null?id:recordId;
        if (key==null) throw DoctorVisitService.missing();
        var row=records.get(key,user);
        model.addAttribute("row",row);
        if ("Edit".equals(page)) model.addAllAttributes(records.options(user,row));
        return VIEWS+page;
    }

    @PostMapping({"/{page:Create|Edit}","/Edit/{recordId}"})
    String save(@PathVariable(required=false) String page,@PathVariable(required=false) Integer recordId,
                @RequestParam(name="RecordId",required=false) Integer posted,@RequestParam Map<String,String> form,
                @AuthenticationPrincipal HospitalPrincipal user,Model model,RedirectAttributes flash) {
        boolean edit=!"Create".equals(page);
        Integer id=edit?(recordId==null?posted:recordId):null;
        if (edit && (id==null || (posted!=null && !id.equals(posted)))) throw DoctorVisitService.missing();
        try {
            records.save(id, MedicalRecordRequest.from(form), user);
            flash.addFlashAttribute("success",edit?"Cập nhật bệnh án thành công!":"Tạo bệnh án thành công!");
            return INDEX;
        } catch(IllegalArgumentException|DataIntegrityViolationException ex) {
            var row=new HashMap<String,Object>(form);
            row.put("RecordId",id);
            var existing=edit ? records.get(id,user) : null;
            model.addAllAttributes(records.options(user,existing));
            model.addAttribute("row",row);
            model.addAttribute("error",ex instanceof IllegalArgumentException?ex.getMessage():"Vui lòng kiểm tra thông tin bệnh án.");
            return VIEWS+(edit?"Edit":"Create");
        }
    }

    @PostMapping({"/Delete","/Delete/{recordId}"})
    String delete(@PathVariable(required=false) Integer recordId,@RequestParam(name="RecordId",required=false) Integer posted,
                  @AuthenticationPrincipal HospitalPrincipal user,RedirectAttributes flash) {
        Integer id=recordId==null?posted:recordId;
        if (id==null || (posted!=null && !id.equals(posted))) throw DoctorVisitService.missing();
        try {
            records.delete(id,user);
            flash.addFlashAttribute("success","Xóa bệnh án thành công!");
        } catch (DataIntegrityViolationException ex) {
            flash.addFlashAttribute("error","Không thể xóa bệnh án đã liên kết với chỉ định, đơn thuốc hoặc hóa đơn.");
        }
        return INDEX;
    }
}
