package com.benhvien.htttbenhvien.service;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class WebMenuService {
    private final JdbcClient db;
    private static final String SELECT="""
        SELECT m.MenuID,m.MenuName,m.MenuURL,m.ParentID,m.DisplayOrder,m.IconClass,m.RoleRequired,p.MenuName ParentName
        FROM dbo.WebMenus m LEFT JOIN dbo.WebMenus p ON m.ParentID=p.MenuID
        """;

    public WebMenuService(JdbcClient db) { this.db=db; }

    public List<Map<String,Object>> list(String search) {
        return db.sql(SELECT+" WHERE :q='' OR CHARINDEX(:q,m.MenuName)>0 ORDER BY m.DisplayOrder,m.MenuID")
                .param("q",search).query().listOfRows();
    }

    public Map<String,Object> get(int id) {
        return db.sql(SELECT+" WHERE m.MenuID=?").param(id).query().listOfRows()
                .stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<Map<String,Object>> parents(Integer id) {
        return db.sql("SELECT MenuID,MenuName FROM dbo.WebMenus WHERE ParentID IS NULL AND MenuID<>? ORDER BY DisplayOrder,MenuID")
                .param(id==null?0:id).query().listOfRows();
    }

    public static boolean validUrl(String value) {
        if(value==null || value.isBlank() || value.startsWith("//")) return false;
        try {
            URI uri=URI.create(value);
            return (!uri.isAbsolute() && uri.getRawAuthority()==null)
                    || (("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())) && uri.getHost()!=null);
        } catch(IllegalArgumentException ex) {return false;}
    }

    private static String field(Map<String,String> form,String key,int max) {
        String v=form.get(key);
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
    public void save(Integer id,Map<String,String> form) {
        String name=field(form,"MenuName",100),url=field(form,"MenuUrl",255);
        if(name==null || !validUrl(url)) throw new IllegalArgumentException("Vui lòng nhập tên menu và đường dẫn hợp lệ.");
        Integer parent=number(form.get("ParentId"));
        if(id!=null) get(id);
        if(parent!=null) {
            if(parent.equals(id) || db.sql("SELECT COUNT(*) FROM dbo.WebMenus WITH(UPDLOCK,HOLDLOCK) WHERE MenuID=? AND ParentID IS NULL")
                    .param(parent).query(Integer.class).single()==0)
                throw new IllegalArgumentException("Vui lòng chọn một menu gốc làm menu cha.");
            if(id!=null && children(id)>0) throw new IllegalArgumentException("Hãy chuyển các menu con trước khi đổi cấp menu này.");
        }
        String sql=id==null?"INSERT dbo.WebMenus(MenuName,MenuURL,ParentID,DisplayOrder,IconClass,RoleRequired) VALUES(:name,:url,:parent,:sort,:icon,:role)"
                :"UPDATE dbo.WebMenus SET MenuName=:name,MenuURL=:url,ParentID=:parent,DisplayOrder=:sort,IconClass=:icon,RoleRequired=:role WHERE MenuID=:id";
        var command=db.sql(sql).param("name",name).param("url",url).param("parent",parent).param("sort",number(form.get("DisplayOrder")))
                .param("icon",field(form,"IconClass",50)).param("role",field(form,"RoleRequired",50));
        if(id!=null) command=command.param("id",id);
        if(command.update()!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private int children(int id) {
        return db.sql("SELECT COUNT(*) FROM dbo.WebMenus WITH(UPDLOCK,HOLDLOCK) WHERE ParentID=?").param(id).query(Integer.class).single();
    }

    @Transactional
    public void delete(int id) {
        if(children(id)>0) throw new IllegalArgumentException("Menu đang có menu con. Hãy chuyển hoặc xóa menu con trước.");
        db.sql("DELETE dbo.WebMenus WHERE MenuID=?").param(id).update();
    }
}
