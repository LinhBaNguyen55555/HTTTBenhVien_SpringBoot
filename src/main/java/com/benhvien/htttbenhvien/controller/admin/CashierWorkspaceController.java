package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.security.*;
import com.benhvien.htttbenhvien.service.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/CashierWorkspace")
public class CashierWorkspaceController {
    private final JdbcClient db;
    private final VnPayService vnPay;
    private final CashierBilling cashier;
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private SandboxPaymentAudit sandboxAudit;
    private static final String DESK = "redirect:/Admin/CashierWorkspace/Index";

    public CashierWorkspaceController(JdbcClient db,VnPayService vnPay,CashierBilling cashier) {
        this.db=db;
        this.vnPay=vnPay;
        this.cashier=cashier;
    }

    @GetMapping({"","/","/Index"})
    String index(Model model) {
        model.addAllAttributes(cashier.dashboard());
        return "Areas/Admin/CashierWorkspace/Index";
    }

    @PostMapping("/ProcessPayment")
    String processPayment(@RequestParam int invoiceId,@RequestParam(defaultValue="0") BigDecimal bhytAmount,
                          @RequestParam(defaultValue="0") BigDecimal discountAmount,
                          @RequestParam(defaultValue="Tiền mặt") String paymentMethod,
                          HttpServletRequest request,RedirectAttributes flash) {
        try {
            String gateway=cashier.collect(invoiceId,bhytAmount,discountAmount,paymentMethod,request.getRemoteAddr());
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
        var rows=db.sql("""
                SELECT i.*,p.FullName,p.Phone,p.BHYT_Code BhytCode,FORMAT(i.PaymentDate,'dd/MM/yyyy HH:mm') date FROM dbo.Invoices i
                LEFT JOIN dbo.Patients p ON p.PatientID=i.PatientID LEFT JOIN dbo.MedicalRecords r ON r.RecordID=i.RecordID
                WHERE i.InvoiceID=:id AND (:scoped=0 OR r.DoctorID=:doctor)
                """).param("id",key).param("doctor",user.employeeId()).param("scoped",user.role()==Workspace.DOCTOR?1:0).query().listOfRows();
        if(rows.isEmpty()) throw DoctorVisitService.missing();
        var invoice=rows.getFirst();
        model.addAttribute("invoice",invoice); model.addAttribute("isPaid",DoctorBilling.PAID.contains(Objects.toString(invoice.get("Status"),"")));
        model.addAttribute("lines",db.sql("SELECT ItemName,ItemType,Quantity,UnitPrice,Quantity*UnitPrice amount FROM dbo.InvoiceDetails WHERE InvoiceID=? ORDER BY InvDetailID")
                .param(key).query().listOfRows());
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
