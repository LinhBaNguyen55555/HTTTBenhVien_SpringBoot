package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.ArticleRequest;
import com.benhvien.htttbenhvien.service.ArticleService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/Article")
public class ArticleController {
    private static final String VIEWS="Areas/Admin/Article/";
    private static final String INDEX="redirect:/Admin/Article/Index";
    private final ArticleService articles;

    public ArticleController(ArticleService articles) { this.articles=articles; }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,@RequestParam(defaultValue="") String categoryFilter,
                 @RequestParam(defaultValue="") String statusFilter,Model model) {
        var rows=articles.list(searchString,categoryFilter,statusFilter);
        model.addAttribute("rows",rows);
        model.addAttribute("drafts", rows.isEmpty() ? 0 : rows.getFirst().drafts());
        model.addAttribute("published", rows.isEmpty() ? 0 : rows.getFirst().published());
        model.addAttribute("views", rows.isEmpty() ? 0 : rows.getFirst().views());
        model.addAttribute("categoryFilter",categoryFilter);
        model.addAttribute("statusFilter",statusFilter);
        model.addAttribute("searchString",searchString);
        return VIEWS+"Index";
    }

    @GetMapping("/Create")
    String create(Model model) {
        model.addAttribute("row",Map.of());
        model.addAttribute("authors",articles.authors());
        return VIEWS+"Create";
    }

    @GetMapping({"/{action:Details|Edit|Delete}","/{action:Details|Edit|Delete}/{key}"})
    String show(@PathVariable String action,@PathVariable(required=false) Integer key,@RequestParam(required=false) Integer id,Model model) {
        Integer selected=key==null?id:key;
        if(selected==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var row=articles.get(selected);
        model.addAttribute("row",row);
        if(action.equals("Details")) model.addAttribute("safeContent",org.jsoup.Jsoup.clean(
                row.Content().replace("\n","<br>"),"/",org.jsoup.safety.Safelist.relaxed().preserveRelativeLinks(true)));
        if(action.equals("Edit")) model.addAttribute("authors",articles.authors());
        return VIEWS+action;
    }

    @PostMapping({"/{action:Edit|Create|Delete}","/{action:Edit|Delete}/{key}"})
    String submit(@PathVariable String action,@PathVariable(required=false) Integer key,@RequestParam(name="ArticleId",required=false) Integer id,
                  @RequestParam(name="ThumbnailFile",required=false) org.springframework.web.multipart.MultipartFile photo,
                  @RequestParam Map<String,String> form,Model model,RedirectAttributes flash) {
        if(!action.equals("Create") && (id==null || key!=null && !key.equals(id))) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if(action.equals("Delete")) {
            try {articles.delete(id); flash.addFlashAttribute("success","Xóa bài viết thành công!");}
            catch(IllegalArgumentException ex){flash.addFlashAttribute("error",ex.getMessage());}
            return INDEX;
        }
        Integer selected=action.equals("Create")?null:id;
        try {articles.save(selected,ArticleRequest.from(form),photo);}
        catch(IllegalArgumentException | org.springframework.dao.DataIntegrityViolationException ex) {
            model.addAttribute("row",form);
            model.addAttribute("authors",articles.authors());
            model.addAttribute("error",ex instanceof IllegalArgumentException?ex.getMessage():"Vui lòng kiểm tra đường dẫn trùng, độ dài nội dung hoặc tác giả.");
            return VIEWS+action;
        }
        flash.addFlashAttribute("success",selected==null?"Tạo bài viết thành công!":"Cập nhật bài viết thành công!");
        return INDEX;
    }
}
