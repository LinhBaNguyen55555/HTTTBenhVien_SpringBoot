package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.catalog.CatalogImages;
import java.text.Normalizer;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ArticleService {
    private final JdbcClient db;
    private final CatalogImages images;
    private static final String FROM=" FROM dbo.Articles a LEFT JOIN dbo.Employees e ON e.EmpID=a.AuthorID ";
    public ArticleService(JdbcClient db,CatalogImages images){this.db=db;this.images=images;}

    public List<Map<String,Object>> list(String search,String category,String status) {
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
            """).param("q",search).param("cat",category).param("status",status).query().listOfRows();
    }

    public Map<String,Object> get(int id) {
        return db.sql("SELECT a.*,e.FullName,CONVERT(char(10),a.PublishDate,103) dateShort,FORMAT(a.PublishDate,'dd/MM/yyyy HH:mm') dateFull"
                +FROM+" WHERE a.ArticleID=?").param(id).query().listOfRows().stream().findFirst()
                .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    public List<Map<String,Object>> authors() {
        return db.sql("SELECT EmpID,FullName FROM dbo.Employees ORDER BY FullName,EmpID").query().listOfRows();
    }

    private static String required(Map<String,String> form,String key) {
        String v=form.get(key);
        if(v==null || v.isBlank()) throw new IllegalArgumentException("Vui lòng nhập đủ tiêu đề, nội dung, danh mục và tác giả.");
        return v;
    }
    private static String slug(String title) {
        return Normalizer.normalize(title.toLowerCase(Locale.ROOT).strip().replace('đ','d'),Normalizer.Form.NFD)
                .replaceAll("\\p{M}+","").replaceAll("[^a-z0-9\\s-]","").replaceAll("[\\s-]+","-").replaceAll("^-|-$","");
    }

    @Transactional
    public void save(Integer id,Map<String,String> form,MultipartFile file) {
        String title=required(form,"Title"),content=required(form,"Content"),category=required(form,"Category");
        int author;
        try {author=Integer.parseInt(required(form,"AuthorId"));} catch(NumberFormatException ex){throw new IllegalArgumentException("Vui lòng chọn tác giả.");}
        String slug=form.get("Slug");
        if(slug==null || slug.isBlank()) slug=slug(title);
        if(slug.isBlank() || slug.contains("/") || slug.contains("?") || slug.contains("#"))
            throw new IllegalArgumentException("Đường dẫn bài viết không hợp lệ.");
        String status=form.get("Status");
        if(status==null || status.isBlank()) status="Draft";
        String thumb=file==null || file.isEmpty()?null:images.saveArticleThumbnail(file);
        String sql=id==null?"""
            INSERT dbo.Articles(Title,Slug,Summary,Content,Category,AuthorID,Status,ThumbnailUrl,PublishDate,ViewCount)
            VALUES(:title,:slug,:summary,:content,:category,:author,:status,:thumb,GETDATE(),0)
            """:"""
            UPDATE dbo.Articles SET Title=:title,Slug=:slug,Summary=:summary,Content=:content,Category=:category,AuthorID=:author,
                   Status=:status,ThumbnailUrl=COALESCE(:thumb,ThumbnailUrl) WHERE ArticleID=:id
            """;
        var stmt=db.sql(sql).param("title",title).param("slug",slug).param("summary",form.get("Summary")).param("content",content)
                .param("category",category).param("author",author).param("status",status).param("thumb",thumb);
        if(id!=null) stmt=stmt.param("id",id);
        if(stmt.update()!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @Transactional
    public void delete(int id) {db.sql("DELETE dbo.Articles WHERE ArticleID=?").param(id).update();}
}
