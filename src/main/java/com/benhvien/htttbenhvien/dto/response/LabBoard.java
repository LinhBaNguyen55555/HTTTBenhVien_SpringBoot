package com.benhvien.htttbenhvien.dto.response;

import java.util.List;
import java.util.Map;

public record LabBoard(List<Map<String,Object>> pending, List<Map<String,Object>> active,
                       List<Map<String,Object>> completed, int completedCount, long completedToday,
                       long totalToday, List<Stat> statistics) {
    public record Stat(String name, int amount) {}
}
