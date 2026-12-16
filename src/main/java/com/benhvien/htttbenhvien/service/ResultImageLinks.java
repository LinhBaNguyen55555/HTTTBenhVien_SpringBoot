package com.benhvien.htttbenhvien.service;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

public final class ResultImageLinks {
    private static final Pattern SEPARATOR = Pattern.compile(",\\s*(?=(?:https?://|/))", Pattern.CASE_INSENSITIVE);

    private ResultImageLinks() {}

    public static List<String> read(String value) {
        if (value == null || value.isBlank()) return List.of();
        var links = Arrays.stream(SEPARATOR.split(value.strip())).map(String::strip).toList();
        return links.stream().allMatch(link -> link.contains("/") && WebMenuService.validUrl(link))
                ? links : List.of();
    }
}
