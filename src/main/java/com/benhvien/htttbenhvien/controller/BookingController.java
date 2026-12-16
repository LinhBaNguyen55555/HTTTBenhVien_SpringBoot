package com.benhvien.htttbenhvien.controller;

import java.time.LocalDate;
import java.util.Map;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.service.PatientBookingService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@SitePage
public class BookingController {
    private static final String PATIENT = "SELECT PatientID,FullName,Phone,Email,CONVERT(char(10),DOB,23) AS DOB,Gender,CitizenID,BHYT_Code,Address,Occupation,WorkplaceOrSchool FROM dbo.Patients ";
    private final PatientBookingService bookings;
    private final JdbcClient db;
    BookingController(PatientBookingService bookings,JdbcClient db) { this.bookings=bookings; this.db=db; }

    @GetMapping({"/Booking","/Booking/Index"})
    String index(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam(required=false) Integer khoa,
                 @RequestParam(required=false) Integer doctorId,Model model) {
        int id=user.patientId();
        model.addAttribute("patient",db.sql(PATIENT+"WHERE PatientID=:id").param("id",id).query().singleRow());
        model.addAttribute("relatives",db.sql(PATIENT+"WHERE CreatedByPatientId=:id ORDER BY FullName").param("id",id).query().listOfRows());
        var doctors=db.sql("SELECT EmpID,DeptID,FullName,Specialty FROM dbo.Employees WHERE JobTitle LIKE N'%Bác sĩ%' ORDER BY FullName").query().listOfRows();
        model.addAttribute("doctors",doctors);
        model.addAttribute("departments",db.sql("""
                SELECT d.DeptID,d.DeptName FROM dbo.Departments d JOIN dbo.DeptTypes t ON t.DeptTypeID=d.DeptTypeID
                WHERE t.DeptTypeName=N'Lâm sàng' ORDER BY d.DeptName
                """).query().listOfRows());
        model.addAttribute("selectedDept",doctorId==null ? khoa : doctors.stream().filter(d->doctorId.equals(d.get("EmpID"))).map(d->d.get("DeptID")).findFirst().orElse(khoa));
        model.addAttribute("selectedDoctor",doctorId);
        model.addAttribute("today",LocalDate.now());
        return "Booking/Index";
    }

    @PostMapping("/Booking/Index")
    String save(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam Map<String,String> form,Model model,RedirectAttributes flash) {
        try {
            bookings.book(user.patientId(),form);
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
