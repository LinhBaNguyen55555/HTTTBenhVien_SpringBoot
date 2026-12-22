package com.benhvien.htttbenhvien.dto.response;

public record NewsArticle(int ArticleID, String Title, String Slug, String ThumbnailUrl,
                          String Summary, String Category, Integer AuthorID, Integer ViewCount,
                          String dateShort, String FullName, String AvatarUrl, String JobTitle,
                          String DeptName, String Content) {
    public String getInitial() {
        return FullName == null || FullName.isBlank() ? "?" : FullName.substring(0,1);
    }

    public String getAvatar() {
        return AvatarUrl != null && AvatarUrl.startsWith("https://") ? AvatarUrl : "/assets/img/imagedoctor/" + AvatarUrl;
    }
}
