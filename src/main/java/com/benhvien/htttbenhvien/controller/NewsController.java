package com.benhvien.htttbenhvien.controller;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;
import jakarta.servlet.http.HttpServletRequest;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SitePage
public class NewsController {
    private static final int PAGE_SIZE = 10;
    private static final String SELECT = """
            SELECT a.ArticleID,a.Title,a.Slug,a.ThumbnailUrl,a.Summary,TRIM(a.Category) Category,a.AuthorID,a.ViewCount,
                   CONVERT(char(10),a.PublishDate,103) dateShort,e.FullName,e.AvatarUrl,e.JobTitle,d.DeptName
            """;
    private static final String FROM = """
             FROM dbo.Articles a LEFT JOIN dbo.Employees e ON e.EmpID=a.AuthorID LEFT JOIN dbo.Departments d ON d.DeptID=e.DeptID
            """;
    private final JdbcClient db;
    private final String featuredSlug;

    NewsController(JdbcClient db, @Value("${news.featured-slug:}") String featuredSlug) {
        this.db = db;
        this.featuredSlug = featuredSlug.strip();
    }

    @GetMapping({"/News","/News/Index"})
    String index(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="all") String category,
                 @RequestParam(defaultValue="") String search,Model model) {
        var categories = db.sql("""
                SELECT DISTINCT TRIM(Category) AS name FROM dbo.Articles
                WHERE Status='Published' AND TRIM(Category)<>'' ORDER BY name
                """).query(String.class).list();
        category = category.strip();
        if (category.isEmpty()) category = "all";
        if (category.equals("Tin tức bệnh viện") && !categories.contains(category) && categories.contains("Bệnh viện")) {
            category = "Bệnh viện";
        }
        search = search.strip();
        boolean filtered = !category.equals("all") || !search.isEmpty();
        String where = """
                 WHERE a.Status='Published' AND (:category='all' OR TRIM(a.Category)=:category)
                 AND (:search='' OR CHARINDEX(:search,a.Title)>0 OR CHARINDEX(:search,a.Summary)>0
                      OR CHARINDEX(:search,a.Content)>0)
                """;
        var params=Map.of("category",category,"search",search);
        int total=db.sql("SELECT COUNT(*) FROM dbo.Articles a "+where).params(params).query(Integer.class).single();
        int count=Math.max(1,Math.ceilDiv(total,PAGE_SIZE));
        page=Math.clamp(page,1,count);
        int offset = (page-1)*PAGE_SIZE;
        // Giữ cùng thứ tự ở mọi trang để bài được ghim không bị lặp ở trang tiếp theo.
        var articles=db.sql(SELECT+FROM+where+"""
                ORDER BY CASE WHEN a.Slug=:pinned THEN 0 ELSE 1 END, a.PublishDate DESC,a.ArticleID ASC
                OFFSET :offset ROWS FETCH NEXT :size ROWS ONLY
                """).params(params).param("pinned",filtered ? "" : featuredSlug)
                .param("offset",offset).param("size",PAGE_SIZE).query().listOfRows();
        var pages=new TreeSet<Integer>(List.of(1,count));
        for(int i=Math.max(1,page-2);i<=Math.min(count,page+2);i++) pages.add(i);
        boolean showLead = !filtered && page == 1 && !articles.isEmpty();
        if (showLead) {
            var lead = articles.getFirst();
            model.addAttribute("lead",lead);
            model.addAttribute("pinned",!featuredSlug.isEmpty() && featuredSlug.equals(lead.get("Slug")));
        }
        model.addAttribute("rest",showLead ? articles.subList(1,articles.size()) : articles);
        model.addAttribute("filtered",filtered);
        model.addAttribute("total",total); model.addAttribute("page",page); model.addAttribute("totalPages",count);
        model.addAttribute("pages",List.copyOf(pages));
        model.addAttribute("first",offset+1);
        model.addAttribute("last",offset+articles.size());
        model.addAttribute("category",category); model.addAttribute("search",search);
        model.addAttribute("categories",categories);
        return "News/Index";
    }

    @Transactional
    @GetMapping("/tin-tuc/{slug}")
    public String details(@PathVariable String slug,Model model,HttpServletRequest request,
                          @RequestParam(defaultValue="1") int page,
                          @RequestParam(defaultValue="all") String category,
                          @RequestParam(defaultValue="") String search) {
        model.addAttribute("page",Math.max(1,page));
        model.addAttribute("category",category);
        model.addAttribute("search",search);
        if(db.sql("UPDATE dbo.Articles SET ViewCount=COALESCE(ViewCount,0)+1 WHERE Slug=:slug AND Status='Published'")
                .param("slug",slug).update()!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var article=db.sql(SELECT+",a.Content "+FROM+" WHERE a.Slug=:slug").param("slug",slug).query().singleRow();
        String fullName=(String) article.get("FullName"), avatar=(String)article.get("AvatarUrl");
        article.put("initial",fullName==null || fullName.isBlank()?"?":fullName.substring(0,1));
        article.put("avatar",avatar!=null && avatar.startsWith("https://") ? avatar : "/assets/img/imagedoctor/"+avatar);
        String content=(String)article.get("Content");
        model.addAttribute("article",article);
        String safeContent = Jsoup.clean(content,request.getRequestURL().toString(),Safelist.relaxed().preserveRelativeLinks(true));
        var body = Jsoup.parseBodyFragment(safeContent).body();
        String text = body.text().strip();
        boolean pending = (text.isBlank() || text.equals("Nội dung...") || text.equals("Nội dung…"))
                && body.select("img, table").isEmpty();
        model.addAttribute("pending",pending);
        model.addAttribute("readMinutes",Math.max(1,Math.ceilDiv(text.split("\\s+").length,200)));
        model.addAttribute("safeContent",safeContent);
        model.addAttribute("shareUrl",URLEncoder.encode(request.getRequestURL().toString(),StandardCharsets.UTF_8));
        var colors=Map.of("Sức khỏe","#20c997","Tim mạch","#dc3545","Thần kinh","#6f42c1","Nhi khoa","#fd7e14","Dinh dưỡng","#198754","Tin tức bệnh viện","#e83e8c");
        model.addAttribute("color",colors.getOrDefault(String.valueOf(article.get("Category")),"#0d6efd"));
        var related=db.sql("SELECT TOP (4) Slug,Title,ThumbnailUrl,Category,CONVERT(varchar(10),PublishDate,103) dateShort FROM dbo.Articles WHERE ArticleID<>:id AND Status='Published' AND (Category=:cat OR AuthorID=:author) ORDER BY CASE WHEN Category=:cat THEN 0 ELSE 1 END,PublishDate DESC,ArticleID DESC")
                .param("id",article.get("ArticleID")).param("cat",article.get("Category")).param("author",article.get("AuthorID")).query().listOfRows();
        model.addAttribute("related",related);
        var departmentIds = new HashMap<String,Integer>();
        db.sql("""
                SELECT LOWER(TRIM(DeptName)), DeptID FROM dbo.Departments
                WHERE LOWER(TRIM(DeptName)) IN (N'khoa tim mạch',N'khoa thần kinh',N'khoa ngoại tổng hợp',N'khoa nhi',N'khoa xét nghiệm')
                """).query((rs,i) -> Map.entry(rs.getString(1),rs.getInt(2))).list()
                .forEach(entry -> departmentIds.put(entry.getKey(),entry.getValue()));
        model.addAttribute("departmentIds",departmentIds);
        return "News/Details";
    }
}
