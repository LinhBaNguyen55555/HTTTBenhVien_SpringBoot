package com.benhvien.htttbenhvien.dto.response;

import java.util.List;
import java.util.Map;

public record CatalogPage(List<Map<String,Object>> rows, int number, int pages, int total, Map<String,Object> summary) {}
