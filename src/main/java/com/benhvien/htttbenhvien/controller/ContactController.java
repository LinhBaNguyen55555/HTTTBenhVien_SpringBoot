package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.dto.request.ContactRequest;
import com.benhvien.htttbenhvien.service.ContactService;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@SitePage
public class ContactController {
    private final ContactService contacts;
    ContactController(ContactService contacts) { this.contacts = contacts; }

    @GetMapping({"/Contact","/Contact/Index"})
    String index() { return "Contact/Index"; }

    @PostMapping("/Contact/Index")
    String send(@RequestParam("FullName") String name,@RequestParam("Email") String email,
                @RequestParam(name="Phone",defaultValue="") String phone,@RequestParam("Subject") String subject,
                @RequestParam("MessageContent") String message, Model model, RedirectAttributes flash) {
        if (!contacts.submit(new ContactRequest(name,email,phone,subject,message))) {
            model.addAttribute("formError","Vui lòng kiểm tra lại thông tin liên hệ.");
            return "Contact/Index";
        }
        flash.addFlashAttribute("sent","Cảm ơn bạn đã liên hệ. Bệnh viện đã nhận được lời nhắn của bạn.");
        return "redirect:/Contact/Index";
    }
}
