package com.benhvien.htttbenhvien.controller;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@SitePage
public class ContactController {
    private final JdbcClient db;
    ContactController(JdbcClient db) { this.db = db; }

    @GetMapping({"/Contact","/Contact/Index"})
    String index() { return "Contact/Index"; }

    @PostMapping("/Contact/Index")
    String send(@RequestParam("FullName") String name,@RequestParam("Email") String email,
                @RequestParam(name="Phone",defaultValue="") String phone,@RequestParam("Subject") String subject,
                @RequestParam("MessageContent") String message, Model model, RedirectAttributes flash) {
        if (name.isBlank() || name.length()>100 || !email.matches("[^@\\s]+@[^@\\s]+") || email.length()>100
                || phone.length()>15 || subject.isBlank() || subject.length()>200 || message.isBlank()) {
            model.addAttribute("formError","Vui lòng kiểm tra lại thông tin liên hệ.");
            return "Contact/Index";
        }
        db.sql("""
                INSERT dbo.Contacts(FullName,Email,Phone,Subject,MessageContent,Status,SubmitDate)
                VALUES(:name,:email,:phone,:subject,:message,'New',GETDATE())
                """).param("name",name).param("email",email).param("phone",phone).param("subject",subject).param("message",message).update();
        flash.addFlashAttribute("sent","Cảm ơn bạn đã liên hệ. Bệnh viện đã nhận được lời nhắn của bạn.");
        return "redirect:/Contact/Index";
    }
}
