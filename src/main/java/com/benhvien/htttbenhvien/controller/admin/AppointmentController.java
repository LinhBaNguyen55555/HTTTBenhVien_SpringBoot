package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.AppointmentRequest;
import com.benhvien.htttbenhvien.dto.response.AppointmentOptions;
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
@RequestMapping("/Admin/Appointment")
public class AppointmentController {
    private static final String INDEX="redirect:/Admin/Appointment/Index";
    private static final String VIEWS="Areas/Admin/Appointment/";
    private final AppointmentService visits;
    public AppointmentController(AppointmentService visits) {this.visits=visits;}

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,@RequestParam(defaultValue="") String statusFilter,
                 @AuthenticationPrincipal HospitalPrincipal user,Model model) {
        var rows=visits.list(searchString,statusFilter,user);
        var counts=new HashMap<String,Integer>();
        for(var row:rows) counts.merge(Objects.toString(row.Status(),""),1,Integer::sum);
        model.addAttribute("rows",rows);
        model.addAttribute("counts",counts);
        model.addAttribute("statusFilter",AppointmentService.statusKey(statusFilter));
        model.addAttribute("searchString",searchString);
        return VIEWS+"Index";
    }

    @GetMapping("/GetTimeSlots") @ResponseBody
    List<String> slots(@RequestParam int scheduleId,@AuthenticationPrincipal HospitalPrincipal user) {
        return visits.slots(scheduleId,user);
    }

    private void options(Model model, AppointmentOptions options) {
        model.addAttribute("patients", options.patients());
        model.addAttribute("schedules", options.schedules());
    }

    @GetMapping("/Create")
    String create(@AuthenticationPrincipal HospitalPrincipal user,Model model) {
        model.addAttribute("row",Map.of());
        options(model, visits.options(false,null,user));
        return VIEWS+"Create";
    }

    @GetMapping({"/{page:Edit|Details|Delete}","/{page:Edit|Details|Delete}/{appId}"})
    String page(@PathVariable String page,@PathVariable(required=false) Integer appId,@RequestParam(required=false) Integer id,
                @AuthenticationPrincipal HospitalPrincipal user,Model model) {
        Integer key=appId==null?id:appId;
        if (key==null) throw DoctorVisitService.missing();
        var row=visits.get(key,user);
        model.addAttribute("row",row);
        model.addAttribute("statusKey",AppointmentService.statusKey(row.Status()));
        if ("Edit".equals(page)) options(model, visits.options(true,row.ScheduleId(),user));
        return VIEWS+page;
    }

    @PostMapping({"/{page:Create|Edit}","/Edit/{appId}"})
    String save(@PathVariable(required=false) String page,@PathVariable(required=false) Integer appId,
                @RequestParam(name="AppId",required=false) Integer posted,@RequestParam Map<String,String> form,
                @AuthenticationPrincipal HospitalPrincipal user,Model model,RedirectAttributes flash) {
        boolean edit=!"Create".equals(page);
        Integer id=edit?(appId==null?posted:appId):null;
        if (edit && (id==null || (posted!=null && !id.equals(posted)))) throw DoctorVisitService.missing();
        try {
            visits.save(id, AppointmentRequest.from(form), user);
            flash.addFlashAttribute("success",edit?"Cập nhật lịch hẹn thành công!":"Thêm lịch hẹn thành công!");
            return INDEX;
        } catch(IllegalArgumentException|DataIntegrityViolationException ex) {
            var row=new HashMap<String,Object>(form);
            row.put("AppId",id);
            Integer existing=edit?visits.get(id,user).ScheduleId():null;
            options(model, visits.options(edit,existing,user));
            model.addAttribute("row",row);
            model.addAttribute("statusKey",AppointmentService.statusKey(form.get("Status")));
            model.addAttribute("error",ex instanceof IllegalArgumentException?ex.getMessage():"Vui lòng kiểm tra thông tin lịch hẹn.");
            return VIEWS+(edit?"Edit":"Create");
        }
    }

    @PostMapping({"/Delete","/Delete/{appId}"})
    String delete(@PathVariable(required=false) Integer appId,@RequestParam(name="AppId",required=false) Integer posted,
                  @AuthenticationPrincipal HospitalPrincipal user,RedirectAttributes flash) {
        Integer id=appId==null?posted:appId;
        if (id==null || (posted!=null && !id.equals(posted))) throw DoctorVisitService.missing();
        try {
            visits.delete(id,user);
            flash.addFlashAttribute("success","Xóa lịch hẹn thành công!");
        } catch (DataIntegrityViolationException ex) {
            flash.addFlashAttribute("error","Không thể xóa lịch hẹn đã liên kết với bệnh án.");
        }
        return INDEX;
    }
}
