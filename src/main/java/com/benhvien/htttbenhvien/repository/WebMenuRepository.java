package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.MenuOption;
import com.benhvien.htttbenhvien.dto.response.WebMenuRow;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class WebMenuRepository {
    private final JdbcClient db;

    private static final String SELECT="""
        SELECT m.MenuID,m.MenuName,m.MenuURL,m.ParentID,m.DisplayOrder,m.IconClass,m.RoleRequired,p.MenuName ParentName
        FROM dbo.WebMenus m LEFT JOIN dbo.WebMenus p ON m.ParentID=p.MenuID
        """;

    public List<WebMenuRow> list(String search) {
        return db.sql(SELECT+" WHERE :q='' OR CHARINDEX(:q,m.MenuName)>0 ORDER BY m.DisplayOrder,m.MenuID")
                .param("q",search).query(WebMenuRow.class).list();
    }

    public Optional<WebMenuRow> get(int id) {
        return db.sql(SELECT+" WHERE m.MenuID=?").param(id).query(WebMenuRow.class).optional();
    }

    public List<MenuOption> parents(Integer id) {
        return db.sql("SELECT MenuID,MenuName FROM dbo.WebMenus WHERE ParentID IS NULL AND MenuID<>? ORDER BY DisplayOrder,MenuID")
                .param(id==null?0:id).query(MenuOption.class).list();
    }

    public record Link(int id, Integer parent, String label, String url) {}

    public List<Link> links() {
        return db.sql("SELECT MenuID,ParentID,MenuName,MenuURL FROM dbo.WebMenus ORDER BY DisplayOrder,MenuID")
                .query((rs,i) -> new Link(rs.getInt(1),rs.getObject(2,Integer.class),rs.getString(3),rs.getString(4))).list();
    }

    public boolean rootExists(int parent) {
        return db.sql("SELECT COUNT(*) FROM dbo.WebMenus WITH(UPDLOCK,HOLDLOCK) WHERE MenuID=? AND ParentID IS NULL")
                    .param(parent).query(Integer.class).single()>0;
    }

    public int children(int id) {
        return db.sql("SELECT COUNT(*) FROM dbo.WebMenus WITH(UPDLOCK,HOLDLOCK) WHERE ParentID=?").param(id).query(Integer.class).single();
    }

    public int save(Integer id,String name,String url,Integer parent,Integer sort,String icon,String role) {
        String sql=id==null?"INSERT dbo.WebMenus(MenuName,MenuURL,ParentID,DisplayOrder,IconClass,RoleRequired) VALUES(:name,:url,:parent,:sort,:icon,:role)"
                :"UPDATE dbo.WebMenus SET MenuName=:name,MenuURL=:url,ParentID=:parent,DisplayOrder=:sort,IconClass=:icon,RoleRequired=:role WHERE MenuID=:id";
        var command=db.sql(sql).param("name",name).param("url",url).param("parent",parent).param("sort",sort)
                .param("icon",icon).param("role",role);
        if(id!=null) command=command.param("id",id);
        return command.update();
    }

    public void delete(int id) { db.sql("DELETE dbo.WebMenus WHERE MenuID=?").param(id).update(); }
}
