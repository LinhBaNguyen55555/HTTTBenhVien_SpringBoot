package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.WalkInRequest;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import com.benhvien.htttbenhvien.service.ReceptionService;
import java.time.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/ReceptionWorkspace")
public class ReceptionWorkspaceController {
    private static final String BACK="redirect:/Admin/ReceptionWorkspace/Index";
    private final ReceptionService service;

    public ReceptionWorkspaceController(ReceptionService service) { this.service=service; }

    @GetMapping({"","/Index"})
    String index(@AuthenticationPrincipal HospitalPrincipal user, Model model) {
        var now = LocalDateTime.now();
        var board = user.role() == Workspace.ADMIN ? service.overview(now) : service.dashboard(now);
        model.addAttribute("appointments", board.appointments());
        model.addAttribute("walkins", board.walkins());
        model.addAttribute("doctors", board.doctors());
        model.addAttribute("totalAppointments", board.totalAppointments());
        model.addAttribute("totalWalkIns", board.walkins().size());
        model.addAttribute("totalToday", board.totalAppointments() + board.walkins().size());
        model.addAttribute("totalPending", board.totalPending());
        model.addAttribute("totalCheckedIn", board.totalCheckedIn());
        model.addAttribute("totalCancelled", board.totalCancelled());
        return "Areas/Admin/ReceptionWorkspace/Index";
    }

    @PostMapping("/AutoConfirmAll")
    String confirmAll(RedirectAttributes flash) {
        var result = service.confirmAll();
        String message = "Đã xác nhận " + result.confirmed() + " lịch hẹn.";
        if (result.skipped() > 0) message += " Bỏ qua " + result.skipped()
                + " lịch có ca đã đóng hoặc giờ hẹn không còn phù hợp.";
        else if (result.confirmed() == 0) message = "Không có lịch hẹn nào đang chờ xác nhận.";
        flash.addFlashAttribute(result.confirmed() == 0 ? "info" : "success", message);
        return BACK;
    }

    @PostMapping("/UpdateStatus")
    String status(@RequestParam int id,@RequestParam String status,RedirectAttributes flash) {
        if(Set.of("Confirmed","Xác nhận","Đã xác nhận").contains(status)) {
            service.confirm(id);
        } else if (Set.of("Cancelled","Hủy","Hủy lịch").contains(status)) {
            service.cancel(id,"Lễ tân hủy lịch");
        } else throw new IllegalArgumentException("Trạng thái lịch hẹn không hợp lệ.");
        flash.addFlashAttribute("success","Đã cập nhật trạng thái lịch hẹn thành công!");
        return BACK;
    }

    @PostMapping("/CancelAppointment")
    String cancel(@RequestParam int id,@RequestParam(defaultValue="Lễ tân hủy lịch") String reason,RedirectAttributes flash) {
        service.cancel(id,reason);
        flash.addFlashAttribute("success","Đã hủy lịch hẹn thành công!");
        return BACK;
    }

    @PostMapping("/CheckIn")
    String checkIn(@RequestParam int appointmentId,@RequestParam int doctorId,RedirectAttributes flash) {
        service.checkIn(appointmentId,doctorId);
        flash.addFlashAttribute("success","Đã tiếp nhận bệnh nhân và chuyển sang Phòng khám thành công!");
        return BACK;
    }

    @PostMapping("/WalkIn")
    String walkIn(@RequestParam Map<String,String> form, RedirectAttributes flash) {
        try {
            LocalDate dob = LocalDate.parse(form.getOrDefault("DateOfBirth",""));
            int doctor = Integer.parseInt(form.getOrDefault("DoctorId",""));
            service.walkIn(WalkInRequest.from(form, dob, doctor));
            flash.addFlashAttribute("success","Đã đăng ký khám trực tiếp cho bệnh nhân "+form.get("FullName")+" thành công!");
            return BACK;
        } catch (DateTimeException | NumberFormatException ex) {
            flash.addFlashAttribute("error","Vui lòng kiểm tra ngày sinh và bác sĩ tiếp nhận.");
        } catch (IllegalArgumentException | DataIntegrityViolationException ex) {
            error(ex,flash);
        }
        var draft = new HashMap<>(form);
        draft.keySet().retainAll(Set.of("FullName","PhoneNumber","Email","Gender","DateOfBirth","CitizenId",
                "BhytCode","Address","Occupation","WorkplaceOrSchool","Reason","DoctorId"));
        flash.addFlashAttribute("intakeDraft",draft);
        return BACK;
    }

    @ExceptionHandler({IllegalArgumentException.class,DataIntegrityViolationException.class})
    String error(RuntimeException ex,RedirectAttributes flash) {
        flash.addFlashAttribute("error",ex instanceof IllegalArgumentException ? ex.getMessage() : "Thông tin tiếp nhận không hợp lệ. Vui lòng kiểm tra lại.");
        return BACK;
    }
}
