package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.dto.request.ProfileUpdateRequest;
import com.benhvien.htttbenhvien.dto.response.AppointmentNotifications;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.service.PatientProfileEditor;
import com.benhvien.htttbenhvien.service.PatientProfileService;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@SitePage
public class ProfileController {
    private final PatientProfileService profiles;
    private final PatientProfileEditor editor;

    ProfileController(PatientProfileService profiles, PatientProfileEditor editor) {
        this.profiles=profiles;
        this.editor=editor;
    }

    private int family(HospitalPrincipal user, Integer patientId, Model model) {
        int id = patientId == null ? user.patientId() : patientId;
        model.addAttribute("selectedId",id);
        model.addAttribute("ownerId",user.patientId());
        model.addAttribute("family",profiles.family(user.patientId()));
        return id;
    }

    @GetMapping({"/Profile","/Profile/Index"})
    String index(@AuthenticationPrincipal HospitalPrincipal user, @RequestParam(required=false) Integer patientId, Model model) {
        int id = family(user,patientId,model);
        var page = profiles.overview(user.patientId(), id);
        model.addAttribute("patient", page.patient());
        model.addAttribute("appointments", page.appointments());
        model.addAttribute("pendingStatuses", page.pendingStatuses());
        model.addAttribute("visitCount", page.visitCount());
        model.addAttribute("prescriptionCount", page.prescriptionCount());
        return "Profile/Index";
    }

    @GetMapping("/Profile/MedicalHistory")
    String history(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam(required=false) Integer patientId,Model model) {
        int id = family(user,patientId,model);
        model.addAttribute("records",profiles.history(user.patientId(),id));
        return "Profile/MedicalHistory";
    }

    @GetMapping({"/Profile/RecordDetails", "/Profile/RecordDetails/{recordId}"})
    String details(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam(required=false) Integer id,
                   @PathVariable(required=false) Integer recordId, Model model) {
        if (id == null && recordId == null) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
        var page = profiles.record(user.patientId(), recordId == null ? id : recordId);
        model.addAttribute("record", page.record());
        model.addAttribute("patient", page.patient());
        model.addAttribute("prescriptions", page.prescriptions());
        model.addAttribute("prescriptionLabels", page.prescriptionLabels());
        model.addAttribute("detailsByPrescription", page.detailsByPrescription());
        model.addAttribute("services", page.services());
        return "Profile/RecordDetails";
    }

    @GetMapping("/Profile/Edit")
    String edit(@AuthenticationPrincipal HospitalPrincipal user, Model model) {
        model.addAttribute("patient",profiles.member(user.patientId(),user.patientId()));
        return "Profile/Edit";
    }

    @PostMapping("/Profile/Edit")
    String save(@AuthenticationPrincipal HospitalPrincipal user, @RequestParam Map<String,String> input,
                @RequestParam(value="avatarFile",required=false) MultipartFile photo, Model model, RedirectAttributes flash) {
        try {
            editor.update(user.patientId(), ProfileUpdateRequest.from(input), photo);
        } catch (java.time.format.DateTimeParseException ex) {
            model.addAttribute("error","Vui lòng nhập ngày sinh hợp lệ.");
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error",ex.getMessage());
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            model.addAttribute("error","Vui lòng kiểm tra lại CCCD/CMND và mã thẻ BHYT. Thông tin có thể đã được sử dụng.");
        } catch (IOException ex) {
            model.addAttribute("error","Không thể đọc hoặc lưu ảnh đại diện.");
        }
        if (model.containsAttribute("error")) {
            model.addAttribute("submitted",input);
            return edit(user,model);
        }
        flash.addFlashAttribute("success","Cập nhật thông tin thành công!");
        return "redirect:/Profile/Index";
    }

    @GetMapping("/Profile/GetNotifications")
    @ResponseBody
    AppointmentNotifications notifications(@AuthenticationPrincipal HospitalPrincipal user) {
        return profiles.notifications(user.patientId());
    }
}
