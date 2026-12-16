package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@SitePage
public class AccountController {
    private final com.benhvien.htttbenhvien.service.PatientRegistrationService registration;
    AccountController(com.benhvien.htttbenhvien.service.PatientRegistrationService registration) { this.registration=registration; }

    @GetMapping("/Account/Register")
    String register(@AuthenticationPrincipal HospitalPrincipal user) {
        return user == null ? "Account/Register" : "redirect:/Home/Index";
    }

    @PostMapping("/Account/Register")
    String submit(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam(name="FullName", defaultValue="") String name,
                  @RequestParam(name="PhoneNumber", defaultValue="") String phone,@RequestParam(name="Password", defaultValue="") String password,
                  @RequestParam(name="ConfirmPassword", defaultValue="") String confirmation, org.springframework.ui.Model model,
                  org.springframework.web.servlet.mvc.support.RedirectAttributes flash) {
        if (user != null) return "redirect:/";
        try { registration.register(name,phone.strip(),password,confirmation); }
        catch (IllegalArgumentException ex) {
            model.addAttribute("fullName",name);
            model.addAttribute("phoneNumber",phone);
            model.addAttribute("formError",ex.getMessage());
            if (ex instanceof com.benhvien.htttbenhvien.service.PatientRegistrationService.InvalidRegistration invalid)
                model.addAttribute("fieldErrors",invalid.fields());
            return "Account/Register";
        }
        flash.addFlashAttribute("registered",true);
        return "redirect:/Account/Login";
    }

    @GetMapping("/Account/Login")
    String login(@AuthenticationPrincipal HospitalPrincipal user) {
        return user == null ? "Account/Login" : "redirect:/Home/Index";
    }

    @GetMapping("/Admin/Account/Login")
    String staff(@AuthenticationPrincipal HospitalPrincipal user) {
        if(user==null) return "Areas/Admin/Account/Login";
        return user.patientId()==null ? "redirect:/Admin/Home/Index" : "redirect:/Home/Index";
    }

    @GetMapping("/login")
    String entry(@RequestParam(defaultValue="staff") String portal,@AuthenticationPrincipal HospitalPrincipal user) {
        return "patient".equals(portal) ? login(user) : staff(user);
    }
}
