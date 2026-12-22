package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.ContactResolution;
import com.benhvien.htttbenhvien.service.ContactService;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller("adminContactController")
@RequestMapping("/Admin/Contact")
public class ContactController {
    private final ContactService contacts;
    public ContactController(ContactService contacts) { this.contacts=contacts; }

    @GetMapping({"","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,@RequestParam(defaultValue="") String statusFilter,Model model) {
        var summary = contacts.list(searchString,statusFilter);
        model.addAttribute("contacts",summary.contacts());
        model.addAttribute("unresolved",summary.unresolved());
        model.addAttribute("resolved",summary.resolved());
        model.addAttribute("searchString",searchString);
        model.addAttribute("statusFilter",statusFilter);
        return "Areas/Admin/Contact/Index";
    }

    private void contact(Integer id,Model model) {
        if(id==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        model.addAttribute("contact",contacts.get(id));
    }

    @GetMapping({"/Details","/Details/{contactId}"})
    String details(@PathVariable(required=false) Integer contactId,@RequestParam(required=false) Integer id,Model model) {
        contact(contactId==null?id:contactId,model);
        model.addAttribute("employees",contacts.employees());
        return "Areas/Admin/Contact/Details";
    }

    @PostMapping("/Resolve")
    String resolve(@RequestParam("ContactId") int id,@RequestParam("Status") String status,
                   @RequestParam(name="ResolvedBy",required=false) Integer employee,@RequestParam(name="ResolveNote",required=false) String note,
                   RedirectAttributes flash) {
        contacts.resolve(new ContactResolution(id,status,employee,note));
        flash.addFlashAttribute("success","Cập nhật trạng thái liên hệ thành công!");
        return "redirect:/Admin/Contact/Details/"+id;
    }

    @GetMapping({"/Delete","/Delete/{contactId}"})
    String confirm(@PathVariable(required=false) Integer contactId,@RequestParam(required=false) Integer id,Model model) {
        contact(contactId==null?id:contactId,model);
        return "Areas/Admin/Contact/Delete";
    }

    @PostMapping({"/Delete","/Delete/{contactId}"})
    String delete(@PathVariable(required=false) Integer contactId,@RequestParam(required=false) Integer id, RedirectAttributes flash) {
        if(contactId == null && id == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if(contacts.delete(contactId==null?id:contactId))
            flash.addFlashAttribute("success","Xóa liên hệ thành công!");
        return "redirect:/Admin/Contact/Index";
    }
}
