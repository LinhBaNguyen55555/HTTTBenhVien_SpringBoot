package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.response.InventoryAlerts;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import com.benhvien.htttbenhvien.service.StockCatalogService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.thymeleaf.context.LazyContextVariable;

@ControllerAdvice(basePackageClasses=AdminLayout.class)
public class AdminLayout {
    private final StockCatalogService inventory;
    public AdminLayout(StockCatalogService inventory) { this.inventory = inventory; }

    public String mask(String value) {
        if (value == null || value.isBlank()) return "—";
        String digits = value.strip();
        return "•••• " + (digits.length() > 4 ? digits.substring(digits.length() - 4) : "");
    }

    @ModelAttribute
    void populate(@AuthenticationPrincipal HospitalPrincipal user,HttpServletRequest request,Model model) {
        if (user == null) return;
        var path=request.getRequestURI().substring(request.getContextPath().length()).split("/");
        String controller = path.length>2 ? path[2] : "Home";
        model.addAttribute("currentController",controller);
        model.addAttribute("workspaceReadOnly",user.role() == Workspace.ADMIN && controller.endsWith("Workspace"));
        model.addAttribute("navigation", StaffNavigation.forRole(user.role()));
        model.addAttribute("staffLanding", user.role().landingPage());
        model.addAttribute("workDay", LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        model.addAttribute("staffPrivacy", this);
        // Resolve only when the full admin layout renders, never on polling or form posts.
        if (user.role() == Workspace.ADMIN) {
            model.addAttribute("inventoryAlerts", new LazyContextVariable<InventoryAlerts>() {
                @Override protected InventoryAlerts loadValue() {
                    return inventory.inventoryAlerts();
                }
            });
        }
        model.addAttribute("staffName",user.displayName());
        model.addAttribute("staffRole",user.role().name());
        model.addAttribute("roleName",user.role().name().equals("ADMIN") ? "Quản trị viên" : user.role().getLabel());
    }
}
