package com.benhvien.htttbenhvien.controller;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import jakarta.servlet.http.HttpServletRequest;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SitePage
public class NewsController {
    private static final String SELECT = """
            SELECT a.ArticleID,a.Title,a.Slug,a.ThumbnailUrl,a.Summary,a.Category,a.AuthorID,a.ViewCount,
                   FORMAT(a.PublishDate,'dd/MM/yyyy','vi-VN') dateShort,FORMAT(a.PublishDate,'dd MMM yyyy','en-US') dateMedium,
                   FORMAT(a.PublishDate,'dd MMMM yyyy','vi-VN') dateLong,e.FullName,e.AvatarUrl,e.JobTitle,d.DeptName
            """;
    private static final String FROM = """
             FROM dbo.Articles a LEFT JOIN dbo.Employees e ON e.EmpID=a.AuthorID LEFT JOIN dbo.Departments d ON d.DeptID=e.DeptID
            """;
    private final JdbcClient db;
    NewsController(JdbcClient db) { this.db=db; }

    @GetMapping({"/News","/News/Index"})
    String index(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="all") String category,
                 @RequestParam(defaultValue="") String search,Model model) {
        String where=" WHERE a.Status='Published' AND (:category='all' OR a.Category=:category) AND (:search='' OR CHARINDEX(:search,a.Title)>0 OR CHARINDEX(:search,a.Summary)>0 OR CHARINDEX(:search,a.Content)>0)";
        var params=Map.of("category",category,"search",search);
        int total=db.sql("SELECT COUNT(*) FROM dbo.Articles a"+where).params(params).query(Integer.class).single();
        int count=Math.max(1,(int)Math.ceil(total/10.0));
        page=Math.clamp(page,1,count);
        var articles=db.sql(SELECT+FROM+where+" ORDER BY a.PublishDate DESC,a.ArticleID ASC OFFSET :offset ROWS FETCH NEXT 10 ROWS ONLY")
                .params(params).param("offset",(page-1)*10).query().listOfRows();
        var pages=new TreeSet<Integer>(List.of(1,count));
        for(int i=Math.max(1,page-2);i<=Math.min(count,page+2);i++) pages.add(i);
        model.addAttribute("featured",articles.stream().limit(1).toList());
        model.addAttribute("rest",articles.stream().skip(1).toList());
        model.addAttribute("total",total); model.addAttribute("page",page); model.addAttribute("totalPages",count);
        model.addAttribute("pages",List.copyOf(pages)); model.addAttribute("shown",Math.min(page*10,total));
        model.addAttribute("category",category); model.addAttribute("search",search);
        model.addAttribute("categories",List.of("all","Sức khỏe","Tim mạch","Thần kinh","Nhi khoa","Dinh dưỡng","Công nghệ y tế","Tin tức bệnh viện"));
        return "News/Index";
    }

    @Transactional
    @GetMapping("/tin-tuc/{slug}")
    public String details(@PathVariable String slug,Model model,HttpServletRequest request) {
        if(db.sql("UPDATE dbo.Articles SET ViewCount=COALESCE(ViewCount,0)+1 WHERE Slug=:slug AND Status='Published'")
                .param("slug",slug).update()!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var article=db.sql(SELECT+",a.Content "+FROM+" WHERE a.Slug=:slug").param("slug",slug).query().singleRow();
        String fullName=(String) article.get("FullName"), avatar=(String)article.get("AvatarUrl");
        article.put("initial",fullName==null || fullName.isBlank()?"?":fullName.substring(0,1));
        article.put("avatar",avatar!=null && avatar.startsWith("https://") ? avatar : "/assets/img/imagedoctor/"+avatar);
        String content=(String)article.get("Content");
        model.addAttribute("article",article);
        model.addAttribute("readMinutes",Math.max(1,content.length()/200));
        model.addAttribute("safeContent",Jsoup.clean(content,request.getRequestURL().toString(),Safelist.relaxed().preserveRelativeLinks(true)));
        model.addAttribute("shareUrl",URLEncoder.encode(request.getRequestURL().toString(),StandardCharsets.UTF_8));
        var colors=Map.of("Sức khỏe","#20c997","Tim mạch","#dc3545","Thần kinh","#6f42c1","Nhi khoa","#fd7e14","Dinh dưỡng","#198754","Tin tức bệnh viện","#e83e8c");
        model.addAttribute("color",colors.getOrDefault(String.valueOf(article.get("Category")),"#0d6efd"));
        var related=db.sql("SELECT TOP (4) Slug,Title,ThumbnailUrl,Category,CONVERT(varchar(10),PublishDate,103) dateShort FROM dbo.Articles WHERE ArticleID<>:id AND Status='Published' AND (Category=:cat OR AuthorID=:author) ORDER BY PublishDate DESC")
                .param("id",article.get("ArticleID")).param("cat",article.get("Category")).param("author",article.get("AuthorID")).query().listOfRows();
        model.addAttribute("related",related);
        return "News/Details";
    }
}
