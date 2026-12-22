package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.ServiceOrderRequest;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.service.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/RecordService")
public class RecordServiceController {
    private static final String VIEWS="Areas/Admin/RecordService/";
    private static final String INDEX="redirect:/Admin/RecordService/Index";
    private final RecordServiceDirectory orders;
    public RecordServiceController(RecordServiceDirectory orders){this.orders=orders;}

    @GetMapping({"","/","/Index"})
    String index(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam(defaultValue="") String searchString,
                 @RequestParam(defaultValue="") String statusFilter,Model model){
        model.addAllAttributes(orders.page(user,searchString,statusFilter));
        model.addAttribute("searchString",searchString);
        model.addAttribute("statusFilter",statusFilter);
        return VIEWS+"Index";
    }
    @GetMapping("/Create")
    String create(@AuthenticationPrincipal HospitalPrincipal user,Model model){
        model.addAttribute("row",Map.of("ExecuteDate",LocalDate.now().toString(),"Status","Chờ thực hiện"));
        model.addAttribute("options",orders.options(user));
        return VIEWS+"Create";
    }
    @GetMapping({"/{action:Details|Edit|Delete}","/{action:Details|Edit|Delete}/{key}"})
    String show(@AuthenticationPrincipal HospitalPrincipal user,@PathVariable String action,@PathVariable(required=false) Integer key,
                @RequestParam(required=false) Integer id,Model model){
        Integer selected=key!=null?key:id;
        if(selected==null) throw DoctorVisitService.missing();
        var row=orders.get(user,selected,false);
        model.addAttribute("row",row);
        if(action.equals("Edit"))model.addAttribute("options",orders.options(user));
        model.addAttribute("imageLinks",ResultImageLinks.read(row.ResultImages()));
        return VIEWS+action;
    }
    @PostMapping({"/{action:Create|Edit|Delete}","/{action:Edit|Delete}/{key}"})
    String save(@AuthenticationPrincipal HospitalPrincipal user,@PathVariable String action,@PathVariable(required=false) Integer key,
                @RequestParam(name="RsId",required=false) Integer id,@RequestParam Map<String,String> form,
                @RequestParam(value="imageFiles",required=false) List<MultipartFile> imageFiles,
                Model model,RedirectAttributes flash){
        if(!action.equals("Create") && (id==null || key!=null && !key.equals(id))) throw DoctorVisitService.missing();
        var data=new LinkedHashMap<>(form);
        try {
            if(action.equals("Delete")) orders.delete(user,id);
            else orders.save(user,action.equals("Create")?null:id,ServiceOrderRequest.from(data),imageFiles);
        } catch(IllegalArgumentException|DateTimeException|DataIntegrityViolationException ex){
            String message=ex instanceof IllegalArgumentException && !(ex instanceof NumberFormatException)?ex.getMessage():"Vui lòng kiểm tra bệnh án, dịch vụ, bác sĩ và ngày thực hiện.";
            if(action.equals("Delete")){flash.addFlashAttribute("error",message);return INDEX;}
            model.addAttribute("row",data);
            model.addAttribute("options",orders.options(user));
            model.addAttribute("error",message);
            return VIEWS+action;
        }
        flash.addFlashAttribute("success",switch(action){case "Create"->"Tạo chỉ định dịch vụ CLS thành công!";case "Delete"->"Xóa chỉ định thành công!";default->"Cập nhật chỉ định thành công!";});
        return INDEX;
    }
}
