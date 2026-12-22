package com.benhvien.htttbenhvien.dto.response;

import java.util.List;
import java.util.Map;

public record NewsDetails(NewsArticle article, List<NewsPreview> related, Map<String,Integer> departmentIds) {}
