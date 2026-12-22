package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.ClinicalPrescription;
import com.benhvien.htttbenhvien.dto.request.EmergencyIdentity;
import com.benhvien.htttbenhvien.dto.request.EmergencyRequest;
import com.benhvien.htttbenhvien.dto.response.VitalObservation;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.service.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class EmergencyWorkspaceController {
    private static final String BASE="/Admin/EmergencyWorkspace";
    private static final String VIEWS="Areas/Admin/EmergencyWorkspace/";
    private static final String INDEX="redirect:"+BASE+"/Index";
    private final EmergencyVisitService emergency;

    public EmergencyWorkspaceController(EmergencyVisitService emergency) {this.emergency=emergency;}

    @GetMapping({BASE,BASE+"/",BASE+"/Index"})
    String index(Model model) {
        model.addAllAttributes(emergency.dashboard());
        return VIEWS+"Index";
    }
    @GetMapping(BASE+"/Examine")
    String examine(@RequestParam int recordId,Model model) {
        model.addAllAttributes(emergency.examine(recordId));
        return VIEWS+"Examine";
    }
    @GetMapping(BASE+"/GetVitalSignsHistory") @ResponseBody
    List<VitalObservation> history(@RequestParam int recordId) {return emergency.history(recordId);}
    @GetMapping("/Admin/Patient/SearchByPhone") @ResponseBody
    Map<String,Object> search(@RequestParam String phone) {return emergency.lookup(phone.strip());}

    private String save(Runnable action,String success,Integer backTo,RedirectAttributes flash) {
        try {
            action.run();
            flash.addFlashAttribute("success",success);
        } catch (DataIntegrityViolationException|NumberFormatException|java.time.DateTimeException ex) {
            flash.addFlashAttribute("error","Dữ liệu chưa hợp lệ. Vui lòng kiểm tra thông tin vừa nhập.");
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error",ex.getMessage());
        }
        if(backTo==null) return INDEX;
        flash.addAttribute("recordId",backTo);
        return "redirect:"+BASE+"/Examine";
    }

    @PostMapping(BASE+"/Triage")
    String triage(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam Map<String,String> form,RedirectAttributes flash) {
        try {
            int record=emergency.triage(user.employeeId(),EmergencyRequest.Triage.from(form));
            flash.addFlashAttribute("success","Đã tiếp nhận bệnh nhân cấp cứu thành công. Mã HS: #"+record+"!");
        } catch (DataIntegrityViolationException|NumberFormatException|java.time.DateTimeException ex) {
            flash.addFlashAttribute("error","Vui lòng kiểm tra thông tin bệnh nhân và bác sĩ tiếp nhận.");
        } catch (IllegalArgumentException ex) {flash.addFlashAttribute("error",ex.getMessage());}
        if (flash.getFlashAttributes().containsKey("error")) {
            var draft = new HashMap<>(form);
            draft.keySet().retainAll(Set.of("IsAnonymous","FullName","Gender","Age","Phone","Address",
                    "MatchedPatientId","OriginalAddress","TriageLevel","DoctorId","TriageNotes",
                    "BloodPressure","PulseRate","Temperature","SpO2","Height","Weight"));
            if (Boolean.parseBoolean(draft.get("IsAnonymous")))
                draft.keySet().removeAll(Set.of("Phone","Address","MatchedPatientId","OriginalAddress"));
            flash.addFlashAttribute("intakeDraft",draft);
        }
        return INDEX;
    }
    @PostMapping(BASE+"/UpdateTriage")
    String retriage(@RequestParam int recordId,@RequestParam int triageLevel,@RequestParam(required=false) String notes,RedirectAttributes flash) {
        return save(()->emergency.retriage(recordId,triageLevel,notes),"Đã cập nhật mức Triage cho HS #"+recordId+"!",null,flash);
    }
    @PostMapping(BASE+"/UpdatePatientInfo")
    String identity(@RequestParam int patientId,@RequestParam int recordId,@RequestParam Map<String,String> form,RedirectAttributes flash) {
        return save(()->emergency.identify(recordId, patientId, EmergencyIdentity.from(form)),"Đã cập nhật thông tin hành chính bệnh nhân!",recordId,flash);
    }
    @PostMapping(BASE+"/SaveRecord")
    String saveRecord(@RequestParam("RecordId") int id,@RequestParam Map<String,String> form,RedirectAttributes flash) {
        return save(()->emergency.save(id,EmergencyRequest.Examination.from(form)),"Đã cập nhật thông tin khám cấp cứu!",id,flash);
    }
    @PostMapping(BASE+"/AddEmergencyService")
    String order(@RequestParam("RecordId") int id,@RequestParam("ServiceId") int service,@RequestParam(name="Note",required=false) String note,
                 @AuthenticationPrincipal HospitalPrincipal user,RedirectAttributes flash) {
        return save(()->emergency.order(id,user.employeeId(),service,note),"Chỉ định dịch vụ cận lâm sàng khẩn cấp thành công!",id,flash);
    }
    @PostMapping(BASE+"/DeleteEmergencyService")
    String deleteOrder(@RequestParam("RecordId") int id,@RequestParam("rsId") int rsId,RedirectAttributes flash) {
        return save(()->emergency.deleteOrder(id,rsId),"Đã hủy chỉ định cận lâm sàng thành công!",id,flash);
    }
    @PostMapping(BASE+"/{action:AddPrescription|EditPrescription}")
    String prescribe(@PathVariable String action,@RequestParam("RecordId") int id,@RequestParam(name="PrescriptionId",required=false) Integer rx,
                     @AuthenticationPrincipal HospitalPrincipal user,@RequestParam MultiValueMap<String,String> data,RedirectAttributes flash) {
        if ("EditPrescription".equals(action) != (rx!=null)) throw DoctorVisitService.missing();
        return save(()->emergency.prescribe(id,user.employeeId(), new ClinicalPrescription(rx,data.getOrDefault("MedicineIds",List.of()).stream().map(Integer::valueOf).toList(),
                data.getOrDefault("Quantities",List.of()).stream().map(Integer::valueOf).toList(),data.getOrDefault("Dosages",List.of()),false)),
                rx==null?"Đã kê đơn thuốc cấp cứu khẩn cấp!":"Cập nhật đơn thuốc thành công!",id,flash);
    }
    @PostMapping(BASE+"/DeletePrescription")
    String delete(@RequestParam int recordId,@RequestParam int id,@AuthenticationPrincipal HospitalPrincipal user,RedirectAttributes flash) {
        return save(()->emergency.prescribe(recordId,user.employeeId(), ClinicalPrescription.removal(id)),"Xóa đơn thuốc thành công!",recordId,flash);
    }
    @PostMapping(BASE+"/{action:Transfer|Discharge}")
    String finish(@PathVariable String action,@RequestParam int recordId,@RequestParam Map<String,String> form,RedirectAttributes flash) {
        String message=action.equals("Discharge")?"Bệnh nhân #"+recordId+" đã hoàn tất cấp cứu và xuất viện!":"Đã chuyển bệnh nhân #"+recordId+".";
        return save(()->emergency.finish(recordId,action,EmergencyRequest.Disposition.from(form)),message,null,flash);
    }
}
