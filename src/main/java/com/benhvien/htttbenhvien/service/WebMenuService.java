package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.WebMenuRequest;
import com.benhvien.htttbenhvien.dto.response.Menu;
import com.benhvien.htttbenhvien.dto.response.MenuOption;
import com.benhvien.htttbenhvien.dto.response.WebMenuRow;
import com.benhvien.htttbenhvien.repository.WebMenuRepository;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class WebMenuService {
    private final WebMenuRepository menus;
    public WebMenuService(WebMenuRepository menus) { this.menus=menus; }

    public List<WebMenuRow> list(String search) { return menus.list(search); }

    public WebMenuRow get(int id) {
        return menus.get(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<MenuOption> parents(Integer id) { return menus.parents(id); }

    public Collection<Menu> navigation() {
        var rows = menus.links().stream().map(link -> new Menu(link.id(),link.parent(),link.label(),
                validUrl(link.url()) ? link.url() : "#",new ArrayList<>())).toList();
        var roots = new LinkedHashMap<Integer,Menu>();
        for (var menu : rows) if (menu.parent() == null) roots.put(menu.id(), menu);
        for (var child : rows) {
            var parent = roots.get(child.parent());
            if (parent != null && !"Chuyên khoa".equals(parent.label()) && !parent.url().contains("Specialty"))
                parent.children().add(child);
        }
        return roots.values();
    }

    public static boolean validUrl(String value) {
        if(value==null || value.isBlank() || value.startsWith("//")) return false;
        try {
            URI uri=URI.create(value);
            return (!uri.isAbsolute() && uri.getRawAuthority()==null)
                    || (("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())) && uri.getHost()!=null);
        } catch(IllegalArgumentException ex) {return false;}
    }

    private static String field(String v,int max) {
        if(v==null || v.isBlank()) return null;
        v=v.strip();
        if(v.length()>max) throw new IllegalArgumentException("Thông tin vượt quá độ dài cho phép.");
        return v;
    }

    private static Integer number(String raw) {
        if(raw==null || raw.isBlank()) return null;
        try { return Integer.valueOf(raw); }
        catch(NumberFormatException ex) { throw new IllegalArgumentException("Thứ tự hoặc mã menu chưa hợp lệ."); }
    }

    @Transactional
    public void save(Integer id,WebMenuRequest form) {
        String name=field(form.menuName(),100),url=field(form.menuUrl(),255);
        if(name==null || !validUrl(url)) throw new IllegalArgumentException("Vui lòng nhập tên menu và đường dẫn hợp lệ.");
        Integer parent=number(form.parentId());
        if(id!=null) get(id);
        if(parent!=null) {
            if(parent.equals(id) || !menus.rootExists(parent))
                throw new IllegalArgumentException("Vui lòng chọn một menu gốc làm menu cha.");
            if(id!=null && menus.children(id)>0) throw new IllegalArgumentException("Hãy chuyển các menu con trước khi đổi cấp menu này.");
        }
        int updated = menus.save(id,name,url,parent,number(form.displayOrder()),
                field(form.iconClass(),50),field(form.roleRequired(),50));
        if(updated!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @Transactional
    public void delete(int id) {
        if(menus.children(id)>0) throw new IllegalArgumentException("Menu đang có menu con. Hãy chuyển hoặc xóa menu con trước.");
        menus.delete(id);
    }
}
