package com.benhvien.htttbenhvien.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.Nationalized;

@Getter
@Setter
@Entity
@DynamicInsert
@Table(name = "Articles", schema = "dbo")
public class Article {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ArticleID", nullable = false)
    private Integer articleId;

    @Nationalized
    @Column(name = "Title", nullable = false, length = 255)
    private String title;

    @Column(name = "Slug", nullable = false, unique = true, length = 255)
    private String slug;

    @Column(name = "ThumbnailUrl", length = 500)
    private String thumbnailUrl;

    @Nationalized
    @Column(name = "Summary", length = 500)
    private String summary;

    @Nationalized
    @Column(name = "Content", nullable = false, columnDefinition = "nvarchar(max)")
    private String content;

    @Nationalized
    @Column(name = "Category", nullable = false, length = 100)
    private String category;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "AuthorID", nullable = false)
    private Employee author;

    @ColumnDefault("getdate()")
    @Column(name = "PublishDate", columnDefinition = "datetime")
    private LocalDateTime publishDate;

    @Nationalized
    @ColumnDefault("'Published'")
    @Column(name = "Status", length = 50)
    private String status;

    @ColumnDefault("0")
    @Column(name = "ViewCount")
    private Integer viewCount;
}
