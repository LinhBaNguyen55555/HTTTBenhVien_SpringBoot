package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.request.NewsFilter;
import com.benhvien.htttbenhvien.dto.response.NewsArticle;
import com.benhvien.htttbenhvien.dto.response.NewsPreview;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NewsRepository {
    private final JdbcClient db;

    private static final String SELECT = """
            SELECT a.ArticleID,a.Title,a.Slug,a.ThumbnailUrl,a.Summary,TRIM(a.Category) Category,a.AuthorID,a.ViewCount,
                   CONVERT(char(10),a.PublishDate,103) dateShort,e.FullName,e.AvatarUrl,e.JobTitle,d.DeptName
            """;
    private static final String FROM = """
             FROM dbo.Articles a LEFT JOIN dbo.Employees e ON e.EmpID=a.AuthorID LEFT JOIN dbo.Departments d ON d.DeptID=e.DeptID
            """;
    private static final String WHERE = """
                 WHERE a.Status='Published' AND (:category='all' OR TRIM(a.Category)=:category)
                 AND (:search='' OR CHARINDEX(:search,a.Title)>0 OR CHARINDEX(:search,a.Summary)>0
                      OR CHARINDEX(:search,a.Content)>0)
                """;

    public List<String> categories() {
        return db.sql("""
                SELECT DISTINCT TRIM(Category) AS name FROM dbo.Articles
                WHERE Status='Published' AND TRIM(Category)<>'' ORDER BY name
                """).query(String.class).list();
    }

    private Map<String,String> params(NewsFilter filter) {
        return Map.of("category",filter.category(),"search",filter.search());
    }

    public int count(NewsFilter filter) {
        return db.sql("SELECT COUNT(*) FROM dbo.Articles a "+WHERE)
                .params(params(filter)).query(Integer.class).single();
    }

    private NewsArticle read(ResultSet rs,boolean details) throws SQLException {
        return new NewsArticle(rs.getInt("ArticleID"),rs.getString("Title"),rs.getString("Slug"),
                rs.getString("ThumbnailUrl"),rs.getString("Summary"),rs.getString("Category"),
                rs.getObject("AuthorID",Integer.class),rs.getObject("ViewCount",Integer.class),
                rs.getString("dateShort"),rs.getString("FullName"),rs.getString("AvatarUrl"),
                rs.getString("JobTitle"),rs.getString("DeptName"),details ? rs.getString("Content") : null);
    }

    public List<NewsArticle> list(NewsFilter filter,String pinned,int offset,int size) {
        return db.sql(SELECT+FROM+WHERE+"""
                ORDER BY CASE WHEN a.Slug=:pinned THEN 0 ELSE 1 END, a.PublishDate DESC,a.ArticleID ASC
                OFFSET :offset ROWS FETCH NEXT :size ROWS ONLY
                """).params(params(filter)).param("pinned",pinned)
                .param("offset",offset).param("size",size).query((rs,i) -> read(rs,false)).list();
    }

    public int recordView(String slug) {
        return db.sql("UPDATE dbo.Articles SET ViewCount=COALESCE(ViewCount,0)+1 WHERE Slug=:slug AND Status='Published'")
                .param("slug",slug).update();
    }

    public NewsArticle bySlug(String slug) {
        return db.sql(SELECT+",a.Content "+FROM+" WHERE a.Slug=:slug")
                .param("slug",slug).query((rs,i) -> read(rs,true)).single();
    }

    public List<NewsPreview> related(NewsArticle article) {
        return db.sql("SELECT TOP (4) Slug,Title,ThumbnailUrl,Category,CONVERT(varchar(10),PublishDate,103) dateShort FROM dbo.Articles WHERE ArticleID<>:id AND Status='Published' AND (Category=:cat OR AuthorID=:author) ORDER BY CASE WHEN Category=:cat THEN 0 ELSE 1 END,PublishDate DESC,ArticleID DESC")
                .param("id",article.ArticleID()).param("cat",article.Category()).param("author",article.AuthorID()).query(NewsPreview.class).list();
    }

    public Map<String,Integer> departmentIds() {
        var departmentIds = new HashMap<String,Integer>();
        db.sql("""
                SELECT LOWER(TRIM(DeptName)), DeptID FROM dbo.Departments
                WHERE LOWER(TRIM(DeptName)) IN (N'khoa tim mạch',N'khoa thần kinh',N'khoa ngoại tổng hợp',N'khoa nhi',N'khoa xét nghiệm')
                """).query((rs,i) -> Map.entry(rs.getString(1),rs.getInt(2))).list()
                .forEach(entry -> departmentIds.put(entry.getKey(),entry.getValue()));
        return departmentIds;
    }
}
