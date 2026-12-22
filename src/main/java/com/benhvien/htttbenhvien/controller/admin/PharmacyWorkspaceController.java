package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.DispenseRequest;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import com.benhvien.htttbenhvien.service.PharmacyService;
import com.benhvien.htttbenhvien.service.VnPayService;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/PharmacyWorkspace")
public class PharmacyWorkspaceController {
    private final PharmacyService service;
    private final VnPayService vnPay;
    public PharmacyWorkspaceController(PharmacyService service,VnPayService vnPay) {this.service=service;this.vnPay=vnPay;}
    @GetMapping({"","/Index"})
    String index(Model model) {
        var board = service.dashboard();
        model.addAttribute("pendingPrescriptions", board.pendingPrescriptions());
        model.addAttribute("pendingCount", board.pendingPrescriptions().size());
        model.addAttribute("dispensedToday", board.dispensedToday());
        model.addAttribute("linesById", board.linesById());
        model.addAttribute("totalMedicines", board.totalMedicines());
        model.addAttribute("lowStockMedicines", board.lowStockMedicines());
        model.addAttribute("lowStockCount", board.lowStockMedicines().size());
        model.addAttribute("expiringMedicines", board.expiringMedicines());
        model.addAttribute("expiringCount", board.expiringMedicines().size());
        model.addAttribute("expiredMedicines", board.expiredMedicines());
        model.addAttribute("expiredCount", board.expiredMedicines().size());
        model.addAttribute("lowStockSupplies", board.lowStockSupplies());
        model.addAttribute("lowStockSupplyCount", board.lowStockSupplies().size());
        model.addAttribute("totalAlerts", board.totalAlerts());
        model.addAttribute("paymentLedgerEnabled", board.paymentLedgerEnabled());
        model.addAttribute("vnpayEnabled",vnPay.prescriptionPaymentsAvailable());
        return "Areas/Admin/PharmacyWorkspace/Index";
    }
    @GetMapping({"/PrintPrescription","/PrintPrescription/{prescriptionId}"})
    String print(@RequestParam(required=false) Integer id,@PathVariable(required=false) Integer prescriptionId,Model model,
                 @AuthenticationPrincipal HospitalPrincipal user) {
        if(id==null && prescriptionId==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var receipt = service.print(prescriptionId==null?id:prescriptionId,
                user.role()==Workspace.DOCTOR?user.employeeId():null,
                user.role()==Workspace.EMERGENCY);
        model.addAttribute("order", receipt.order());
        model.addAttribute("lines", receipt.lines());
        model.addAttribute("total", receipt.total());
        return "Areas/Admin/PharmacyWorkspace/PrintPrescription";
    }
    @PostMapping("/DispensePrescription")
    String dispense(@RequestParam int prescriptionId,RedirectAttributes flash) { return submit(prescriptionId,false,null,null,flash); }
    @PostMapping("/PayAndDispensePrescription")
    String collect(@RequestParam int prescriptionId,@RequestParam(required=false) BigDecimal expectedAmount,
                   @AuthenticationPrincipal HospitalPrincipal user,
                   RedirectAttributes flash) {
        return submit(prescriptionId,true,user.employeeId(),expectedAmount,flash);
    }
    @PostMapping("/CreateVnpayPayment")
    String vnPay(@RequestParam int prescriptionId,@RequestParam BigDecimal expectedAmount,
                 @AuthenticationPrincipal HospitalPrincipal user,
                 HttpServletRequest request,RedirectAttributes flash) {
        try { return "redirect:"+vnPay.prescriptionUrl(prescriptionId,expectedAmount,user.employeeId(),request.getRemoteAddr()); }
        catch(IllegalArgumentException ex) { flash.addFlashAttribute("error",ex.getMessage());return "redirect:/Admin/PharmacyWorkspace/Index"; }
    }

    private String submit(int id,boolean collect,Integer employee,BigDecimal expected,RedirectAttributes flash) {
        try {
            service.dispense(new DispenseRequest(id, collect, employee, expected));
            flash.addFlashAttribute("success",(collect?"Đã thu tiền mặt tại nhà thuốc và cấp phát thành công đơn thuốc #":"Đã cấp phát nhanh thành công đơn thuốc #")+id+"!");
        } catch(IllegalArgumentException ex) {
            flash.addFlashAttribute("error",ex.getMessage());
        }
        return "redirect:/Admin/PharmacyWorkspace/Index";
    }
}
