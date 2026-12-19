package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.service.PharmacyService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/PharmacyWorkspace")
public class PharmacyWorkspaceController {
    private final PharmacyService service;
    private final com.benhvien.htttbenhvien.service.VnPayService vnPay;
    public PharmacyWorkspaceController(PharmacyService service,com.benhvien.htttbenhvien.service.VnPayService vnPay) {this.service=service;this.vnPay=vnPay;}
    @GetMapping({"","/Index"})
    String index(Model model) {
        model.addAllAttributes(service.dashboard());
        model.addAttribute("vnpayEnabled",vnPay.prescriptionPaymentsAvailable());
        return "Areas/Admin/PharmacyWorkspace/Index";
    }
    @GetMapping({"/PrintPrescription","/PrintPrescription/{prescriptionId}"})
    String print(@RequestParam(required=false) Integer id,@PathVariable(required=false) Integer prescriptionId,Model model,
                 @org.springframework.security.core.annotation.AuthenticationPrincipal com.benhvien.htttbenhvien.security.HospitalPrincipal user) {
        if(id==null && prescriptionId==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        model.addAllAttributes(service.print(prescriptionId==null?id:prescriptionId,
                user.role()==com.benhvien.htttbenhvien.security.Workspace.DOCTOR?user.employeeId():null,
                user.role()==com.benhvien.htttbenhvien.security.Workspace.EMERGENCY));
        return "Areas/Admin/PharmacyWorkspace/PrintPrescription";
    }
    @PostMapping("/DispensePrescription")
    String dispense(@RequestParam int prescriptionId,RedirectAttributes flash) { return submit(prescriptionId,false,null,null,flash); }
    @PostMapping("/PayAndDispensePrescription")
    String collect(@RequestParam int prescriptionId,@RequestParam(required=false) java.math.BigDecimal expectedAmount,
                   @org.springframework.security.core.annotation.AuthenticationPrincipal com.benhvien.htttbenhvien.security.HospitalPrincipal user,
                   RedirectAttributes flash) {
        return submit(prescriptionId,true,user.employeeId(),expectedAmount,flash);
    }
    @PostMapping("/CreateVnpayPayment")
    String vnPay(@RequestParam int prescriptionId,@RequestParam java.math.BigDecimal expectedAmount,
                 @org.springframework.security.core.annotation.AuthenticationPrincipal com.benhvien.htttbenhvien.security.HospitalPrincipal user,
                 jakarta.servlet.http.HttpServletRequest request,RedirectAttributes flash) {
        try { return "redirect:"+vnPay.prescriptionUrl(prescriptionId,expectedAmount,user.employeeId(),request.getRemoteAddr()); }
        catch(IllegalArgumentException ex) { flash.addFlashAttribute("error",ex.getMessage());return "redirect:/Admin/PharmacyWorkspace/Index"; }
    }

    private String submit(int id,boolean collect,Integer employee,java.math.BigDecimal expected,RedirectAttributes flash) {
        try {
            service.dispense(id,collect,employee,expected);
            flash.addFlashAttribute("success",(collect?"Đã thu tiền mặt tại nhà thuốc và cấp phát thành công đơn thuốc #":"Đã cấp phát nhanh thành công đơn thuốc #")+id+"!");
        } catch(IllegalArgumentException ex) {
            flash.addFlashAttribute("error",ex.getMessage());
        }
        return "redirect:/Admin/PharmacyWorkspace/Index";
    }
}
