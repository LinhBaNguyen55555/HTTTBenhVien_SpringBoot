package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.PatientDirectoryRequest;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import com.benhvien.htttbenhvien.service.*;
import java.io.IOException;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/Patient")
public class PatientController {
    private static final String VIEWS="Areas/Admin/Patient/";
    private static final String INDEX="redirect:/Admin/Patient/Index";
    private final PatientDirectoryService directory;
    private final PatientRegistrationService registration;
    public PatientController(PatientDirectoryService directory,PatientRegistrationService registration) {
        this.directory=directory;
        this.registration=registration;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,@AuthenticationPrincipal HospitalPrincipal user,Model model) {
        var patients=directory.find(searchString,user);
        model.addAttribute("patients",patients);
        model.addAttribute("maleCount",patients.stream().filter(row->Boolean.TRUE.equals(row.Gender())).count());
        model.addAttribute("searchString",searchString);
        return VIEWS+"Index";
    }

    @GetMapping("/Create")
    String create(Model model) {
        model.addAttribute("p",new HashMap<>());
        return VIEWS+"Create";
    }

    @GetMapping({"/{page:Edit|Details|Delete}","/{page:Edit|Details|Delete}/{patientId}"})
    String page(@PathVariable String page,@PathVariable(required=false) Integer patientId,@RequestParam(required=false) Integer id,
                @AuthenticationPrincipal HospitalPrincipal user,Model model) {
        Integer key=patientId==null?id:patientId;
        if (key==null) throw DoctorVisitService.missing();
        model.addAttribute("p",directory.patient(key,user));
        model.addAttribute("canActivate",user.role()==Workspace.RECEPTION);
        return VIEWS+page;
    }

    @PostMapping("/ActivationCode/{patientId}")
    String issueCode(@PathVariable int patientId,@RequestParam(defaultValue="false") boolean verified,
                     @AuthenticationPrincipal HospitalPrincipal user,Model model) {
        String view=page("Details",patientId,null,user,model);
        try {
            model.addAttribute("activationCode",registration.issueCode(patientId,user,verified));
        } catch (IllegalArgumentException ex) {
            model.addAttribute("activationError",ex.getMessage());
        }
        return view;
    }

    @PostMapping({"/{page:Create|Edit}","/Edit/{patientId}"})
    String save(@PathVariable(required=false) String page,@PathVariable(required=false) Integer patientId,
                @RequestParam(required=false,name="PatientId") Integer posted,@RequestParam Map<String,String> form,
                @RequestParam(required=false,name="AvatarUpload") MultipartFile photo,@AuthenticationPrincipal HospitalPrincipal user,
                Model model,RedirectAttributes flash) {
        boolean edit=!"Create".equals(page);
        Integer id=edit?(patientId==null?posted:patientId):null;
        if (edit && (id==null || (posted!=null && !id.equals(posted)))) throw DoctorVisitService.missing();
        try {
            directory.save(id, user, PatientDirectoryRequest.from(form), photo);
            flash.addFlashAttribute("success",edit?"Cập nhật hồ sơ bệnh nhân thành công!":"Thêm hồ sơ bệnh nhân thành công!");
            return INDEX;
        } catch (IllegalArgumentException|DataIntegrityViolationException|IOException ex) {
            var values=new HashMap<String,Object>(form);
            if (edit) {
                var original=directory.patient(id,user);
                values.put("PatientID",id);values.put("PatientId",id);
                values.put("PatientCode",original.PatientCode());values.put("AvatarUrl",original.AvatarUrl());
            }
            model.addAttribute("p",values);
            model.addAttribute("error",ex instanceof IllegalArgumentException?ex.getMessage():
                ex instanceof IOException?"Không thể lưu ảnh. Vui lòng chọn lại ảnh.":"Vui lòng kiểm tra số CCCD, mã BHYT và thông tin hồ sơ.");
            return VIEWS+(edit?"Edit":"Create");
        }
    }

    @PostMapping({"/Delete","/Delete/{patientId}"})
    String delete(@PathVariable(required=false) Integer patientId,@RequestParam(required=false,name="PatientId") Integer posted,
                  @AuthenticationPrincipal HospitalPrincipal user,RedirectAttributes flash) {
        Integer id=patientId==null?posted:patientId;
        if (id==null || (posted!=null && !id.equals(posted))) throw DoctorVisitService.missing();
        try {
            directory.delete(id,user);
            flash.addFlashAttribute("success","Xóa hồ sơ bệnh nhân thành công!");
        } catch (DataIntegrityViolationException ex) {
            flash.addFlashAttribute("error","Không thể xóa bệnh nhân vì hồ sơ đã liên kết với lịch hẹn, bệnh án, hóa đơn hoặc tài khoản.");
        }
        return INDEX;
    }
}
