package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(basePackageClasses=AdminLayout.class)
public class AdminLayout {
    @ModelAttribute
    void populate(@AuthenticationPrincipal HospitalPrincipal user,HttpServletRequest request,Model model) {
        if (user == null) return;
        var path=request.getRequestURI().substring(request.getContextPath().length()).split("/");
        String controller = path.length>2 ? path[2] : "Home";
        model.addAttribute("currentController",controller);
        model.addAttribute("workspaceReadOnly",user.role() == Workspace.ADMIN && controller.endsWith("Workspace"));
        model.addAttribute("staffName",user.displayName());
        model.addAttribute("staffRole",user.role().name());
        model.addAttribute("roleName",user.role().name().equals("ADMIN") ? "Quản trị viên" : user.role().getLabel());
    }
}
