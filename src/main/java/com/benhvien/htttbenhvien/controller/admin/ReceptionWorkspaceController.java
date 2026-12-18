package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.service.ReceptionService;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import java.time.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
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
        model.addAllAttributes(user.role() == Workspace.ADMIN ? service.overview(now) : service.dashboard(now));
        return "Areas/Admin/ReceptionWorkspace/Index";
    }

    @PostMapping("/AutoConfirmAll")
    String confirmAll(RedirectAttributes flash) {
        int n=service.confirmAll();
        flash.addFlashAttribute(n==0?"info":"success",n==0?"Không tìm thấy lịch hẹn trực tuyến nào đang chờ xác nhận từ hôm nay trở đi.":
                "Đã tự động xác thực hàng loạt thành công "+n+" lịch hẹn khám trực tuyến từ hôm nay trở đi!");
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
    String cancel(@RequestParam int id,@RequestParam(defaultValue="Lễ tân hủy lịch do trễ hẹn") String reason,RedirectAttributes flash) {
        service.cancel(id,reason);
        flash.addFlashAttribute("success","Đã hủy lịch hẹn của bệnh nhân do trễ hẹn thành công!");
        return BACK;
    }

    @PostMapping("/CheckIn")
    String checkIn(@RequestParam int appointmentId,@RequestParam int doctorId,RedirectAttributes flash) {
        service.checkIn(appointmentId,doctorId);
        flash.addFlashAttribute("success","Đã tiếp nhận bệnh nhân và chuyển sang Phòng khám thành công!");
        return BACK;
    }

    @PostMapping("/WalkIn")
    String walkIn(@RequestParam Map<String,String> form,@RequestParam("DateOfBirth") LocalDate dob,
                  @RequestParam("DoctorId") int doctor, RedirectAttributes flash) {
        service.walkIn(form,dob,doctor);
        flash.addFlashAttribute("success","Đã đăng ký khám trực tiếp cho bệnh nhân "+form.get("FullName")+" thành công!");
        return BACK;
    }

    @ExceptionHandler({IllegalArgumentException.class,DataIntegrityViolationException.class})
    String error(RuntimeException ex,RedirectAttributes flash) {
        flash.addFlashAttribute("error",ex instanceof IllegalArgumentException ? ex.getMessage() : "Thông tin tiếp nhận không hợp lệ. Vui lòng kiểm tra lại.");
        return BACK;
    }
}
