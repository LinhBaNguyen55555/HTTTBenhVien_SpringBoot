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
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.Nationalized;

@Getter
@Setter
@Entity
@DynamicInsert
@Table(name = "WebMenus", schema = "dbo")
public class WebMenu {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "MenuID", nullable = false)
    private Integer menuId;

    @Nationalized
    @Column(name = "MenuName", nullable = false, length = 100)
    private String menuName;

    @Column(name = "MenuURL", nullable = false, length = 255)
    private String menuUrl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ParentID")
    private WebMenu parent;

    @ColumnDefault("0")
    @Column(name = "DisplayOrder")
    private Integer displayOrder;

    @Column(name = "IconClass", length = 50)
    private String iconClass;

    @Nationalized
    @Column(name = "RoleRequired", length = 50)
    private String roleRequired;
}
