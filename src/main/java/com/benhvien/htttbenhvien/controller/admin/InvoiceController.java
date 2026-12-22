package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.InvoiceRequest;
import com.benhvien.htttbenhvien.service.*;
import java.math.BigDecimal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/Invoice")
public class InvoiceController {
    private static final String VIEWS="Areas/Admin/Invoice/";
    private static final String BACK="redirect:/Admin/Invoice/";
    private final InvoiceService invoices;
    public InvoiceController(InvoiceService invoices) {this.invoices=invoices;}

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,@RequestParam(defaultValue="") String statusFilter,Model model) {
        var rows=invoices.find(searchString,statusFilter);
        var paid=rows.stream().filter(row->"DaThanhToan".equals(row.displayStatus())).toList();
        model.addAttribute("invoices",rows);
        model.addAttribute("paid",paid.size());
        model.addAttribute("unpaid",rows.stream().filter(row->"ChuaThanhToan".equals(row.displayStatus())).count());
        model.addAttribute("revenue",paid.stream().map(row->row.PatientAmount()).filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO,BigDecimal::add));
        model.addAttribute("searchString",searchString);
        model.addAttribute("statusFilter",statusFilter);
        return VIEWS+"Index";
    }

    @GetMapping("/Create")
    String create(Model model) {
        model.addAllAttributes(invoices.options());
        return VIEWS+"Create";
    }

    @GetMapping({"/{page:Details|Edit|Delete}","/{page:Details|Edit|Delete}/{invoiceId}"})
    String page(@PathVariable String page,@PathVariable(required=false) Integer invoiceId,
                @RequestParam(required=false) Integer id,Model model) {
        Integer key=invoiceId==null?id:invoiceId;
        if(key==null) throw DoctorVisitService.missing();
        model.addAttribute("invoice",invoices.invoice(key));
        model.addAttribute("lines",invoices.lines(key));
        if ("Edit".equals(page)) model.addAllAttributes(invoices.options());
        return VIEWS+page;
    }

    @PostMapping({"/{page:Create|Edit}","/Edit/{invoiceId}"})
    String save(@PathVariable(required=false) String page,@PathVariable(required=false) Integer invoiceId,
                @RequestParam(required=false) Integer id,@RequestParam MultiValueMap<String,String> form, RedirectAttributes flash) {
        boolean edit=!"Create".equals(page);
        Integer key=edit?(invoiceId==null?id:invoiceId):null;
        if(edit && key==null) throw DoctorVisitService.missing();
        try {
            int saved=invoices.save(key, InvoiceRequest.from(form));
            flash.addFlashAttribute("success",edit?"Cập nhật hóa đơn thành công!":"Tạo hóa đơn thành công!");
            return BACK+"Details/"+saved;
        } catch (IllegalArgumentException|org.springframework.dao.DataIntegrityViolationException ex) {
            flash.addFlashAttribute("error",ex instanceof IllegalArgumentException && !(ex instanceof NumberFormatException)
                    ? ex.getMessage() : "Dữ liệu hóa đơn không hợp lệ. Vui lòng kiểm tra lại.");
            return BACK+(edit?"Edit/"+key:"Create");
        }
    }

    @PostMapping({"/Delete","/Delete/{invoiceId}"})
    String delete(@PathVariable(required=false) Integer invoiceId,@RequestParam(required=false) Integer id,RedirectAttributes flash) {
        Integer key=invoiceId==null?id:invoiceId;
        if(key==null) throw DoctorVisitService.missing();
        try {
            invoices.delete(key);
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error",ex.getMessage());
            return BACK+"Details/"+key;
        }
        flash.addFlashAttribute("success","Xóa hóa đơn thành công!");
        return BACK+"Index";
    }
}
