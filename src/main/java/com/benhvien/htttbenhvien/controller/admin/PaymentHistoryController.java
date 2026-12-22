package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.PaymentHistoryQuery;
import com.benhvien.htttbenhvien.service.PaymentLedger;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class PaymentHistoryController {
    private final PaymentLedger ledger;
    public PaymentHistoryController(PaymentLedger ledger){this.ledger=ledger;}
    @GetMapping({"/Admin/CashierWorkspace/Transactions","/Admin/PharmacyWorkspace/Transactions"})
    String history(@RequestParam(defaultValue="") String search,@RequestParam(defaultValue="") String status,
                   HttpServletRequest request,Model model) {
        if(!status.isBlank() && !java.util.Set.of("Pending","Paid","Failed","Review").contains(status))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
        boolean pharmacy=request.getRequestURI().contains("/PharmacyWorkspace/");
        model.addAttribute("transactions",ledger.history(new PaymentHistoryQuery(pharmacy,search,status)));
        model.addAttribute("search",search);model.addAttribute("status",status);
        model.addAttribute("back",pharmacy?"/Admin/PharmacyWorkspace/Index":"/Admin/CashierWorkspace/Index");
        return "Areas/Admin/CashierWorkspace/Transactions";
    }
}
