package com.benhvien.htttbenhvien.dto.request;

public record NewsFilter(String category, String search) {
    public boolean filtered() { return !category.equals("all") || !search.isEmpty(); }
}
