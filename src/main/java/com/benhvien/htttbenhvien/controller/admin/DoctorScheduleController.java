package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.DoctorScheduleRequest;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.service.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/DoctorSchedule")
public class DoctorScheduleController {
    private static final String VIEWS="Areas/Admin/DoctorSchedule/";
    private static final String INDEX="redirect:/Admin/DoctorSchedule/Index";
    private final DoctorScheduleService schedules;
    public DoctorScheduleController(DoctorScheduleService schedules) {this.schedules=schedules;}

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(required=false) LocalDate filterDate,@RequestParam(required=false) Integer doctorId, Model model) {
        model.addAttribute("rows",schedules.list(filterDate,doctorId));
        model.addAttribute("doctors",schedules.doctors());
        model.addAttribute("filterDate",filterDate);
        model.addAttribute("selectedDoctor",doctorId==null?null:doctorId.toString());
        return VIEWS+"Index";
    }

    @GetMapping("/Personal")
    String personal(@AuthenticationPrincipal HospitalPrincipal user,Model model) {
        model.addAttribute("rows",schedules.personal(user.employeeId()));
        return VIEWS+"Personal";
    }

    @ModelAttribute("today")
    LocalDate today() { return LocalDate.now(); }

    @GetMapping("/Create")
    String create(Model model) {
        model.addAttribute("row",Map.of("WorkDate",LocalDate.now().plusDays(1),"MaxAppointments",20,"IsAvailable",true));
        model.addAttribute("doctors",schedules.doctors());
        return VIEWS+"Create";
    }

    @GetMapping({"/{page:Edit|Delete}","/{page:Edit|Delete}/{scheduleId}"})
    String page(@PathVariable String page,@PathVariable(required=false) Integer scheduleId,@RequestParam(required=false) Integer id,Model model) {
        Integer key=scheduleId==null?id:scheduleId;
        if(key==null) throw DoctorVisitService.missing();
        var row=schedules.get(key);
        model.addAttribute("row",row);
        model.addAttribute("historical",LocalDate.parse(row.WorkDate()).isBefore(today()));
        if(page.equals("Edit")) model.addAttribute("doctors",schedules.doctors());
        return VIEWS+page;
    }

    @PostMapping({"/{page:Create|Edit}","/Edit/{scheduleId}"})
    String save(@PathVariable(required=false) String page,@PathVariable(required=false) Integer scheduleId,
                @RequestParam(name="ScheduleId",required=false) Integer posted,@RequestParam Map<String,String> form,
                RedirectAttributes flash,Model model) {
        boolean edit=!"Create".equals(page);
        Integer id=edit?(scheduleId==null?posted:scheduleId):null;
        if (edit && (id==null || (posted!=null && !id.equals(posted)))) throw DoctorVisitService.missing();
        var request = DoctorScheduleRequest.from(form);
        try {
            schedules.save(id,request);
            flash.addFlashAttribute("success",edit?"Cập nhật lịch làm việc thành công!":"Thêm lịch làm việc thành công!");
            return INDEX;
        } catch (IllegalArgumentException ex) {
            var row=new HashMap<String,Object>(form);
            row.put("IsAvailable",request.available());
            row.put("ScheduleId",id);
            model.addAttribute("row",row);
            if (edit) model.addAttribute("historical",LocalDate.parse(schedules.get(id).WorkDate()).isBefore(today()));
            model.addAttribute("error",ex.getMessage());
            model.addAttribute("doctors",schedules.doctors());
            return VIEWS+(edit?"Edit":"Create");
        }
    }

    @PostMapping({"/Delete","/Delete/{scheduleId}"})
    String delete(@PathVariable(required=false) Integer scheduleId,@RequestParam(name="ScheduleId",required=false) Integer posted,
                  RedirectAttributes flash) {
        Integer id=scheduleId==null?posted:scheduleId;
        if(id==null || (posted!=null && !id.equals(posted))) throw DoctorVisitService.missing();
        try {
            schedules.delete(id);
            flash.addFlashAttribute("success","Xóa lịch làm việc thành công!");
        } catch (DataIntegrityViolationException ex) {
            flash.addFlashAttribute("error","Không thể xóa ca trực đã có lịch hẹn.");
        }
        return INDEX;
    }
}
