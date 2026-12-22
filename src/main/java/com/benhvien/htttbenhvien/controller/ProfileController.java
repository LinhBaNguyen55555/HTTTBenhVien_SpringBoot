package com.benhvien.htttbenhvien.controller;

import java.util.Map;
import java.time.LocalDate;
import java.io.IOException;
import com.benhvien.htttbenhvien.service.PatientProfileService;
import com.benhvien.htttbenhvien.service.PatientProfileEditor;
import org.springframework.http.*;
import org.springframework.ui.Model;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@SitePage
public class ProfileController {
    private final JdbcClient db;
    private final PatientProfileService profiles;
    private final PatientProfileEditor editor;

    ProfileController(JdbcClient db, PatientProfileService profiles, PatientProfileEditor editor) {
        this.db=db;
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
        model.addAllAttributes(profiles.overview(user.patientId(),id));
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
        model.addAllAttributes(profiles.record(user.patientId(),recordId == null ? id : recordId));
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
            LocalDate dob = LocalDate.parse(input.getOrDefault("Dob",""));
            editor.update(user.patientId(),input.get("FullName"),dob,Boolean.parseBoolean(input.get("Gender")),input,photo);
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
    Map<String,Object> notifications(@AuthenticationPrincipal HospitalPrincipal user) {
        var rows=db.sql("""
                SELECT a.AppID appointmentId,p.PatientID patientId,p.FullName patientName,
                       CONVERT(varchar(10),a.AppDate,103) date,a.TimeSlot time,
                       COALESCE(e.FullName,N'Bác sĩ phòng khám') doctorName,a.Status status
                FROM dbo.Appointments a JOIN dbo.Patients p ON p.PatientID=a.PatientID LEFT JOIN dbo.Employees e ON e.EmpID=a.DoctorID
                WHERE (p.PatientID=:owner OR p.CreatedByPatientId=:owner) AND a.AppDate>=CONVERT(date,GETDATE())
                AND a.Status IN ('Confirmed','DaXacNhan',N'Đã xác nhận',N'Xác nhận') ORDER BY a.AppDate DESC
                """).param("owner",user.patientId()).query().listOfRows();
        return Map.of("success",true,"data",rows);
    }
}
