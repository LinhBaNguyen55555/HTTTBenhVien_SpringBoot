package com.benhvien.htttbenhvien.service;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

public final class ResultImageLinks {
    private static final Pattern SEPARATOR = Pattern.compile("(?:\\r?\\n+|,\\s*(?=(?:https?://|/)))", Pattern.CASE_INSENSITIVE);

    private ResultImageLinks() {}

    public static List<String> read(String value) {
        if (value == null || value.isBlank()) return List.of();
        var links = Arrays.stream(SEPARATOR.split(value.strip())).map(String::strip).filter(s -> !s.isEmpty()).toList();
        return !links.isEmpty() && links.stream().allMatch(link -> link.contains("/") && WebMenuService.validUrl(link))
                ? links : List.of();
    }

    public static String format(List<String> links) {
        if (links == null || links.isEmpty()) return "";
        return String.join(", ", new LinkedHashSet<>(links));
    }
}
