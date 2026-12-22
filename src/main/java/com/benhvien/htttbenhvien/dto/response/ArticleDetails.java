package com.benhvien.htttbenhvien.dto.response;

import java.sql.Timestamp;

public record ArticleDetails(Integer ArticleId, String Title, String Slug, String Summary, String Content,
                             String Category, Integer AuthorId, String FullName, String Status,
                             String ThumbnailUrl, Timestamp PublishDate, Integer ViewCount,
                             String dateShort, String dateFull) {}
