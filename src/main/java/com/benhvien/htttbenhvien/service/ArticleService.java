package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.catalog.CatalogImages;
import com.benhvien.htttbenhvien.dto.request.ArticleRequest;
import com.benhvien.htttbenhvien.dto.response.ArticleDetails;
import com.benhvien.htttbenhvien.dto.response.ArticleRow;
import com.benhvien.htttbenhvien.dto.response.EmployeeOption;
import com.benhvien.htttbenhvien.repository.ArticleRepository;
import java.text.Normalizer;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ArticleService {
    private final ArticleRepository articles;
    private final CatalogImages images;
    public ArticleService(ArticleRepository articles,CatalogImages images){this.articles=articles;this.images=images;}

    public List<ArticleRow> list(String search,String category,String status) {
        return articles.list(search,category,status);
    }

    public ArticleDetails get(int id) {
        return articles.get(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<EmployeeOption> authors() { return articles.authors(); }

    private static String required(String v) {
        if(v==null || v.isBlank()) throw new IllegalArgumentException("Vui lòng nhập đủ tiêu đề, nội dung, danh mục và tác giả.");
        return v;
    }
    private static String slug(String title) {
        return Normalizer.normalize(title.toLowerCase(Locale.ROOT).strip().replace('đ','d'),Normalizer.Form.NFD)
                .replaceAll("\\p{M}+","").replaceAll("[^a-z0-9\\s-]","").replaceAll("[\\s-]+","-").replaceAll("^-|-$","");
    }

    @Transactional
    public void save(Integer id,ArticleRequest form,MultipartFile file) {
        String title=required(form.title());
        required(form.content());
        required(form.category());
        int author;
        try {author=Integer.parseInt(required(form.authorId()));} catch(NumberFormatException ex){throw new IllegalArgumentException("Vui lòng chọn tác giả.");}
        String slug=form.slug();
        if(slug==null || slug.isBlank()) slug=slug(title);
        if(slug.isBlank() || slug.contains("/") || slug.contains("?") || slug.contains("#"))
            throw new IllegalArgumentException("Đường dẫn bài viết không hợp lệ.");
        String status=form.status();
        if(status==null || status.isBlank()) status="Draft";
        String thumb=file==null || file.isEmpty()?null:images.saveArticleThumbnail(file);
        if(articles.save(id,form,author,slug,status,thumb)!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @Transactional
    public void delete(int id) {articles.delete(id);}
}
