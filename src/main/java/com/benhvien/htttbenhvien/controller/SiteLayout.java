package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import com.benhvien.htttbenhvien.service.WebMenuService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(annotations = SitePage.class)
public class SiteLayout {
    private final WebMenuService menus;
    SiteLayout(WebMenuService menus) { this.menus = menus; }

    @ModelAttribute
    void layout(@AuthenticationPrincipal HospitalPrincipal user, Model model) {
        model.addAttribute("viewer", user);
        model.addAttribute("isPatient", user != null && user.role() == Workspace.PATIENT);
        model.addAttribute("menus",menus.navigation());
    }
}
