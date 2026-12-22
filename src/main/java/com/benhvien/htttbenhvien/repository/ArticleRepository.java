package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.request.ArticleRequest;
import com.benhvien.htttbenhvien.dto.response.ArticleDetails;
import com.benhvien.htttbenhvien.dto.response.ArticleRow;
import com.benhvien.htttbenhvien.dto.response.EmployeeOption;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ArticleRepository {
    private final JdbcClient db;

    private static final String FROM=" FROM dbo.Articles a LEFT JOIN dbo.Employees e ON e.EmpID=a.AuthorID ";

    public List<ArticleRow> list(String search,String category,String status) {
        return db.sql("""
            SELECT a.ArticleID,a.Title,a.Slug,a.Summary,a.ThumbnailUrl,a.Category,a.Status,a.ViewCount,e.FullName,
                   CONVERT(char(8),a.PublishDate,3) dateShort,
                   COUNT(CASE WHEN a.Status='Draft' THEN 1 END) OVER() drafts,
                   COUNT(CASE WHEN a.Status='Published' THEN 1 END) OVER() published,
                   SUM(CONVERT(bigint,COALESCE(a.ViewCount,0))) OVER() views
            """+FROM+"""
            WHERE (:q='' OR CHARINDEX(:q,a.Title)>0 OR CHARINDEX(:q,a.Summary)>0)
                AND (:cat='' OR a.Category=:cat) AND (:status='' OR a.Status=:status)
            ORDER BY a.PublishDate DESC,a.ArticleID DESC
            """).param("q",search).param("cat",category).param("status",status).query(ArticleRow.class).list();
    }

    public Optional<ArticleDetails> get(int id) {
        return db.sql("SELECT a.*,e.FullName,CONVERT(char(10),a.PublishDate,103) dateShort,FORMAT(a.PublishDate,'dd/MM/yyyy HH:mm') dateFull"
                +FROM+" WHERE a.ArticleID=?").param(id).query(ArticleDetails.class).optional();
    }
    public List<EmployeeOption> authors() {
        return db.sql("SELECT EmpID,FullName FROM dbo.Employees ORDER BY FullName,EmpID").query(EmployeeOption.class).list();
    }

    public int save(Integer id, ArticleRequest form, int author, String slug, String status, String thumb) {
        String sql=id==null?"""
            INSERT dbo.Articles(Title,Slug,Summary,Content,Category,AuthorID,Status,ThumbnailUrl,PublishDate,ViewCount)
            VALUES(:title,:slug,:summary,:content,:category,:author,:status,:thumb,GETDATE(),0)
            """:"""
            UPDATE dbo.Articles SET Title=:title,Slug=:slug,Summary=:summary,Content=:content,Category=:category,AuthorID=:author,
                   Status=:status,ThumbnailUrl=COALESCE(:thumb,ThumbnailUrl) WHERE ArticleID=:id
            """;
        var stmt=db.sql(sql).param("title",form.title()).param("slug",slug).param("summary",form.summary()).param("content",form.content())
                .param("category",form.category()).param("author",author).param("status",status).param("thumb",thumb);
        if(id!=null) stmt=stmt.param("id",id);
        return stmt.update();
    }

    public void delete(int id) { db.sql("DELETE dbo.Articles WHERE ArticleID=?").param(id).update(); }
}
