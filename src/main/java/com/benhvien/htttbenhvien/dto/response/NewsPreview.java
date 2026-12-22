package com.benhvien.htttbenhvien.dto.response;

/** Tên thuộc tính giữ tương thích với mẫu trang chủ và tin liên quan. */
public record NewsPreview(String Title, String Slug, String Category, String dateShort, String ThumbnailUrl) {}
