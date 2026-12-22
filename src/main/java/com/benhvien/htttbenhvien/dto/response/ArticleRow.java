package com.benhvien.htttbenhvien.dto.response;

public record ArticleRow(Integer ArticleId, String Title, String Summary, String ThumbnailUrl,
                         String Category, String Status, Integer ViewCount, String dateShort,
                         int drafts, int published, long views) {}
