package com.benhvien.htttbenhvien.dto.response;

import java.util.List;

public record NewsPage(NewsArticle lead, boolean pinned, List<NewsArticle> rest, boolean filtered,
                       int total, int page, int totalPages, List<Integer> pages, int first, int last,
                       String category, String search, List<String> categories) {}
