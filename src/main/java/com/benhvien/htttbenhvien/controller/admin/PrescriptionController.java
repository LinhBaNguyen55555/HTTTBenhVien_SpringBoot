package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.PrescriptionRequest;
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
@RequestMapping("/Admin/Prescription")
public class PrescriptionController {
    private static final String VIEWS="Areas/Admin/Prescription/";
    private final PrescriptionDirectory prescriptions;
    public PrescriptionController(PrescriptionDirectory prescriptions){this.prescriptions=prescriptions;}

    @GetMapping({"","/","/Index"})
    String index(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam(defaultValue="") String searchString,
                 @RequestParam(defaultValue="") String statusFilter,Model model){
        model.addAllAttributes(prescriptions.page(user,searchString,statusFilter));
        model.addAttribute("searchString",searchString);
        model.addAttribute("statusFilter",statusFilter);
        return VIEWS+"Index";
    }

    @GetMapping("/Create")
    String create(@AuthenticationPrincipal HospitalPrincipal user,Model model){
        model.addAttribute("row",Map.of("Status","ChoCapPhat"));
        model.addAttribute("lines",List.of());
        model.addAttribute("options",prescriptions.options(user,null));
        return VIEWS+"Create";
    }

    @GetMapping({"/{action:Edit|Delete|Details}","/{action:Edit|Delete|Details}/{key}"})
    String show(@AuthenticationPrincipal HospitalPrincipal user,@PathVariable String action,@PathVariable(required=false) Integer key,
                @RequestParam(required=false) Integer id,Model model){
        Integer selected=key==null?id:key;
        if(selected==null) throw DoctorVisitService.missing();
        model.addAllAttributes(prescriptions.details(user,selected));
        if(action.equals("Edit")) model.addAttribute("options",prescriptions.options(user,selected));
        return VIEWS+action;
    }

    @PostMapping({"/{action:Edit|Delete|Create}","/{action:Edit|Delete}/{key}"})
    String save(@AuthenticationPrincipal HospitalPrincipal user,@PathVariable String action,@PathVariable(required=false) Integer key,
                @RequestParam(required=false) Integer id,@RequestParam(name="PrescriptionId",required=false) Integer formId,
                @RequestParam MultiValueMap<String,String> form,Model model,RedirectAttributes flash){
        Integer selected=id==null?formId:id;
        if(!action.equals("Create") && (selected==null || key!=null && !key.equals(selected))) throw DoctorVisitService.missing();
        try {
            if(action.equals("Delete")){
                prescriptions.delete(user,selected);
                flash.addFlashAttribute("success","Xóa đơn thuốc thành công!");
                return "redirect:/Admin/Prescription/Index";
            }
            int saved=prescriptions.save(user,action.equals("Create")?null:selected,PrescriptionRequest.from(form));
            flash.addFlashAttribute("success",action.equals("Create")?"Tạo đơn thuốc thành công!":"Cập nhật đơn thuốc thành công!");
            return "redirect:/Admin/Prescription/Details/"+saved;
        } catch(IllegalArgumentException|DataIntegrityViolationException ex){
            String message=ex instanceof IllegalArgumentException && !(ex instanceof NumberFormatException)?ex.getMessage():"Vui lòng kiểm tra thuốc, số lượng, bệnh án và bác sĩ.";
            if(action.equals("Delete")) {
                flash.addFlashAttribute("error",message);
                return "redirect:/Admin/Prescription/Index";
            }
            var row=new HashMap<String,String>(form.toSingleValueMap());
            if(selected!=null)row.put("PrescriptionId",selected.toString());
            model.addAttribute("row",row);
            model.addAttribute("error",message);
            model.addAttribute("options",prescriptions.options(user,action.equals("Create")?null:selected));
            var input=PrescriptionRequest.from(form);
            var meds=input.medicineIds();
            var qty=input.quantities();
            var doses=input.dosages();
            var lines=new ArrayList<Map<String,String>>();
            for(int i=0;i<meds.size();i++)lines.add(Map.of("MedicineId",meds.get(i),"Quantity",i<qty.size()?qty.get(i):"","Dosage",i<doses.size()?doses.get(i):""));
            model.addAttribute("lines",lines);
            return VIEWS+action;
        }
    }
}
