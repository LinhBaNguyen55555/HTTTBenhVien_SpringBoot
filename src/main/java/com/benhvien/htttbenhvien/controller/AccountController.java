package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.dto.request.RegistrationRequest;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.service.PatientRegistrationService;
import java.time.LocalDate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@SitePage
public class AccountController {
    private final PatientRegistrationService registration;
    AccountController(PatientRegistrationService registration) { this.registration=registration; }

    @ModelAttribute("today")
    LocalDate today() { return LocalDate.now(); }

    @GetMapping("/Account/Register")
    String register(@AuthenticationPrincipal HospitalPrincipal user,
                    @RequestParam(defaultValue="false") boolean activate,org.springframework.ui.Model model) {
        model.addAttribute("needsCode",activate);
        return user == null ? "Account/Register" : "redirect:/Home/Index";
    }

    @PostMapping("/Account/Register")
    String submit(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam(name="FullName", defaultValue="") String name,
                  @RequestParam(name="PhoneNumber", defaultValue="") String phone,
                  @RequestParam(name="Dob", defaultValue="") String dob,
                  @RequestParam(name="Gender", defaultValue="") String gender,
                  @RequestParam(name="Password", defaultValue="") String password,
                  @RequestParam(name="ConfirmPassword", defaultValue="") String confirmation,
                  @RequestParam(name="ActivationCode",required=false) String code, org.springframework.ui.Model model,
                  org.springframework.web.servlet.mvc.support.RedirectAttributes flash) {
        if (user != null) return "redirect:/";
        try { registration.register(new RegistrationRequest(name, phone.strip(), dob, gender, password, confirmation, code)); }
        catch (IllegalArgumentException | DuplicateKeyException ex) {
            model.addAttribute("fullName",name);
            model.addAttribute("phoneNumber",phone);
            model.addAttribute("dob",dob);
            model.addAttribute("gender",gender);
            model.addAttribute("formError",ex instanceof DuplicateKeyException
                    ? "Thông tin đã được sử dụng. Vui lòng kiểm tra lại với quầy tiếp đón." : ex.getMessage());
            model.addAttribute("existingAccount",ex instanceof PatientRegistrationService.ExistingAccount);
            model.addAttribute("needsCode",ex instanceof PatientRegistrationService.VerificationRequired
                    || (ex instanceof PatientRegistrationService.InvalidRegistration && code!=null));
            if (ex instanceof PatientRegistrationService.InvalidRegistration invalid)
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
