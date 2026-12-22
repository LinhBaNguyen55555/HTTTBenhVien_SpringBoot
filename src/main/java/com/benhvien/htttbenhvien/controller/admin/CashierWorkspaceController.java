package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.PaymentRequest;
import com.benhvien.htttbenhvien.security.*;
import com.benhvien.htttbenhvien.service.*;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/CashierWorkspace")
public class CashierWorkspaceController {
    private final VnPayService vnPay;
    private final CashierBilling cashier;
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private SandboxPaymentAudit sandboxAudit;
    private static final String DESK = "redirect:/Admin/CashierWorkspace/Index";

    public CashierWorkspaceController(VnPayService vnPay,CashierBilling cashier) {
        this.vnPay=vnPay;
        this.cashier=cashier;
    }

    @GetMapping({"","/","/Index"})
    String index(Model model) {
        var board = cashier.dashboard();
        model.addAttribute("unpaidInvoices", board.unpaid().invoices());
        model.addAttribute("TotalUnpaidCount", board.unpaid().invoices().size());
        model.addAttribute("TotalUnpaidAmount", board.unpaid().amount());
        model.addAttribute("paidInvoices", board.paid().invoices());
        model.addAttribute("TotalPaidCount", board.paid().invoices().size());
        model.addAttribute("TotalRevenueToday", board.paid().amount());
        model.addAttribute("emergencyInvoices", board.emergency().invoices());
        model.addAttribute("TotalEmergencyCount", board.emergency().invoices().size());
        model.addAttribute("TotalEmergencyAmount", board.emergency().amount());
        model.addAttribute("paymentLedgerEnabled", board.paymentLedgerEnabled());
        return "Areas/Admin/CashierWorkspace/Index";
    }

    @PostMapping("/ProcessPayment")
    String processPayment(@RequestParam int invoiceId,@RequestParam(defaultValue="0") BigDecimal bhytAmount,
                          @RequestParam(defaultValue="0") BigDecimal discountAmount,
                          @RequestParam(defaultValue="Tiền mặt") String paymentMethod,
                          HttpServletRequest request,RedirectAttributes flash) {
        try {
            String gateway=cashier.collect(new PaymentRequest(invoiceId, bhytAmount, discountAmount, paymentMethod, request.getRemoteAddr()));
            if (gateway!=null) return "redirect:"+gateway;
            flash.addFlashAttribute("success","Thanh toán thành công hóa đơn #"+invoiceId+" cho bệnh nhân!");
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error",ex.getMessage());
        }
        return DESK;
    }

    @GetMapping({"/PrintInvoice","/PrintInvoice/{invoiceId}"})
    String print(@RequestParam(required=false) Integer id,@PathVariable(required=false) Integer invoiceId,
                 @AuthenticationPrincipal HospitalPrincipal user,Model model) {
        Integer key=invoiceId==null?id:invoiceId;
        if(key==null) throw DoctorVisitService.missing();
        var receipt = cashier.print(key, user);
        model.addAttribute("invoice", receipt.invoice());
        model.addAttribute("isPaid", receipt.paid());
        model.addAttribute("lines", receipt.lines());
        return "Areas/Admin/CashierWorkspace/PrintInvoice";
    }
    @GetMapping("/PaymentNotificationVnpay") @ResponseBody
    Map<String,String> notification(HttpServletRequest request) {
        var result=vnPay.settle(request.getParameterMap());
        if(sandboxAudit!=null)sandboxAudit.record("ipn",request.getParameter("vnp_TxnRef"),result);
        return result;
    }
    @GetMapping("/PaymentCallbackVnpay")
    String callback(HttpServletRequest request,Model model,@AuthenticationPrincipal HospitalPrincipal user,RedirectAttributes flash) {
        var result=vnPay.settle(request.getParameterMap());
        if(sandboxAudit!=null)sandboxAudit.record("callback",request.getParameter("vnp_TxnRef"),result);
        if(user!=null && user.role()==Workspace.PHARMACY) {
            flash.addFlashAttribute(Set.of("00","02").contains(result.get("RspCode"))?"success":"error",result.get("Message"));
            return "redirect:/Admin/PharmacyWorkspace/Index";
        }
        if (user!=null && Set.of(Workspace.CASHIER,Workspace.ADMIN,Workspace.ACCOUNTING).contains(user.role())) {
            boolean ok=Set.of("00","02").contains(result.get("RspCode"));
            flash.addFlashAttribute(ok?"success":"error",result.get("Message"));
            return DESK;
        }
        model.addAttribute("message",result.get("Message"));
        return "Areas/Admin/CashierWorkspace/PaymentCallbackVnpay";
    }
}
