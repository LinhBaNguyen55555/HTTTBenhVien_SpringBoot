package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(annotations = SitePage.class)
public class SiteLayout {
    public record Menu(int id, Integer parent, String label, String url, List<Menu> children) {}
    private final JdbcClient db;
    SiteLayout(JdbcClient db) { this.db = db; }

    @ModelAttribute
    void layout(@AuthenticationPrincipal HospitalPrincipal user, Model model) {
        model.addAttribute("viewer", user);
        model.addAttribute("isPatient", user != null && user.role() == Workspace.PATIENT);
        var rows = db.sql("SELECT MenuID,ParentID,MenuName,MenuURL FROM dbo.WebMenus ORDER BY DisplayOrder,MenuID")
                .query((rs,i) -> {
                    String url = rs.getString(4);
                    return new Menu(rs.getInt(1),rs.getObject(2,Integer.class),rs.getString(3),com.benhvien.htttbenhvien.service.WebMenuService.validUrl(url) ? url : "#",new ArrayList<>());
                }).list();
        var roots = new LinkedHashMap<Integer,Menu>();
        for (var menu : rows) if (menu.parent() == null) roots.put(menu.id(), menu);
        for (var child : rows) {
            var parent = roots.get(child.parent());
            if (parent != null && !"Chuyên khoa".equals(parent.label()) && !parent.url().contains("Specialty"))
                parent.children().add(child);
        }
        model.addAttribute("menus",roots.values());
    }
}
