package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.NewsFilter;
import com.benhvien.htttbenhvien.dto.response.NewsDetails;
import com.benhvien.htttbenhvien.dto.response.NewsPage;
import com.benhvien.htttbenhvien.repository.NewsRepository;
import java.util.List;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class NewsService {
    private static final int PAGE_SIZE = 10;
    private final NewsRepository news;
    private final String featuredSlug;

    public NewsService(NewsRepository news, @Value("${news.featured-slug:}") String featuredSlug) {
        this.news = news;
        this.featuredSlug = featuredSlug.strip();
    }

    public NewsPage list(int page,String category,String search) {
        var categories = news.categories();
        category = category.strip();
        if (category.isEmpty()) category = "all";
        if (category.equals("Tin tức bệnh viện") && !categories.contains(category) && categories.contains("Bệnh viện")) {
            category = "Bệnh viện";
        }
        search = search.strip();
        var filter = new NewsFilter(category,search);
        int total = news.count(filter);
        int count = Math.max(1,Math.ceilDiv(total,PAGE_SIZE));
        page = Math.clamp(page,1,count);
        int offset = (page-1)*PAGE_SIZE;
        var articles = news.list(filter,filter.filtered() ? "" : featuredSlug,offset,PAGE_SIZE);
        var pages=new TreeSet<Integer>(List.of(1,count));
        for(int i=Math.max(1,page-2);i<=Math.min(count,page+2);i++) pages.add(i);
        var lead = !filter.filtered() && page == 1 && !articles.isEmpty() ? articles.getFirst() : null;
        boolean pinned = lead != null && !featuredSlug.isEmpty() && featuredSlug.equals(lead.Slug());
        return new NewsPage(lead,pinned,lead == null ? articles : articles.subList(1,articles.size()),
                filter.filtered(),total,page,count,List.copyOf(pages),offset+1,offset+articles.size(),
                category,search,categories);
    }

    @Transactional
    public NewsDetails open(String slug) {
        if (news.recordView(slug) != 1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var article = news.bySlug(slug);
        return new NewsDetails(article,news.related(article),news.departmentIds());
    }
}
