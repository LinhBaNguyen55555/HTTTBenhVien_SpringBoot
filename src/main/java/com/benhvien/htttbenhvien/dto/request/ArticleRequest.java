package com.benhvien.htttbenhvien.dto.request;

import java.util.Map;

public record ArticleRequest(String title, String slug, String summary, String content, String category, String authorId, String status) {
    public static ArticleRequest from(Map<String,String> form) {
        return new ArticleRequest(form.get("Title"),
                form.get("Slug"),
                form.get("Summary"),
                form.get("Content"),
                form.get("Category"),
                form.get("AuthorId"),
                form.get("Status"));
    }
}
