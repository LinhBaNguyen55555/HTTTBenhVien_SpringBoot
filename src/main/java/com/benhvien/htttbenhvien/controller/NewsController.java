package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.service.NewsService;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@SitePage
public class NewsController {
    private final NewsService news;

    NewsController(NewsService news) { this.news = news; }

    @GetMapping({"/News","/News/Index"})
    String index(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="all") String category,
                 @RequestParam(defaultValue="") String search,Model model) {
        var result = news.list(page,category,search);
        if (result.lead() != null) {
            model.addAttribute("lead",result.lead());
            model.addAttribute("pinned",result.pinned());
        }
        model.addAttribute("rest",result.rest());
        model.addAttribute("filtered",result.filtered());
        model.addAttribute("total",result.total());
        model.addAttribute("page",result.page());
        model.addAttribute("totalPages",result.totalPages());
        model.addAttribute("pages",result.pages());
        model.addAttribute("first",result.first());
        model.addAttribute("last",result.last());
        model.addAttribute("category",result.category());
        model.addAttribute("search",result.search());
        model.addAttribute("categories",result.categories());
        return "News/Index";
    }

    @GetMapping("/tin-tuc/{slug}")
    public String details(@PathVariable String slug,Model model,HttpServletRequest request,
                          @RequestParam(defaultValue="1") int page,
                          @RequestParam(defaultValue="all") String category,
                          @RequestParam(defaultValue="") String search) {
        model.addAttribute("page",Math.max(1,page));
        model.addAttribute("category",category);
        model.addAttribute("search",search);
        var details = news.open(slug);
        var article = details.article();
        String content = article.Content();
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
        model.addAttribute("color",colors.getOrDefault(String.valueOf(article.Category()),"#0d6efd"));
        model.addAttribute("related",details.related());
        model.addAttribute("departmentIds",details.departmentIds());
        return "News/Details";
    }
}
