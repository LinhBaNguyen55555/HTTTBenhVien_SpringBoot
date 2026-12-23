package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.dto.request.BookingRequest;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.service.AppointmentAvailability.TimeOption;
import com.benhvien.htttbenhvien.service.PatientBookingService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@SitePage
public class BookingController {
    private final PatientBookingService bookings;

    BookingController(PatientBookingService bookings) { this.bookings = bookings; }

    @GetMapping({"/Booking","/Booking/Index"})
    String index(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam(required=false) Integer khoa,
                 @RequestParam(required=false) Integer doctorId,Model model) {
        var page = bookings.page(user.patientId(), khoa, doctorId);
        model.addAttribute("patient", page.patient());
        model.addAttribute("relatives", page.relatives());
        model.addAttribute("doctors", page.doctors());
        model.addAttribute("departments", page.departments());
        model.addAttribute("selectedDept", page.selectedDept());
        model.addAttribute("selectedDoctor", page.selectedDoctor());
        model.addAttribute("today",LocalDate.now());
        return "Booking/Index";
    }

    @GetMapping("/Booking/GetTimeSlots")
    @ResponseBody
    List<TimeOption> slots(@RequestParam int doctorId, @RequestParam LocalDate date) {
        return bookings.slots(doctorId, date);
    }

    @PostMapping("/Booking/Index")
    String save(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam Map<String,String> form,Model model,RedirectAttributes flash) {
        try {
            bookings.book(user.patientId(), BookingRequest.from(form));
            flash.addFlashAttribute("notice","Đặt lịch khám thành công! Chúng tôi sẽ liên hệ xác nhận trong thời gian sớm nhất.");
            return "redirect:/Booking/Index";
        } catch (IllegalArgumentException | java.time.DateTimeException ex) {
            model.addAttribute("formError",ex instanceof NumberFormatException || ex instanceof java.time.DateTimeException
                    ? "Vui lòng kiểm tra bác sĩ, ngày và giờ khám." : ex.getMessage());
        } catch (DataIntegrityViolationException ex) {
            model.addAttribute("formError","Thông tin hồ sơ không hợp lệ hoặc trùng CCCD, mã BHYT.");
        }
        var submitted = new java.util.HashMap<>(form);
        submitted.keySet().removeIf(key -> !java.util.Set.of("BookingType","SelectedRelativeId","DoctorId","AppDate","TimeSlot","Reason").contains(key)
                && !key.startsWith("Patient."));
        model.addAttribute("submitted", submitted);
        Integer doctorId = null;
        try {
            doctorId = Integer.valueOf(form.get("DoctorId"));
        } catch (NumberFormatException ignored) {
            // Leave the doctor selector empty when the submitted ID is invalid.
        }
        return index(user,null,doctorId,model);
    }
}
