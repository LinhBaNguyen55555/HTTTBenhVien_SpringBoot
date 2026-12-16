package com.benhvien.htttbenhvien.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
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
@Table(name = "RoomTypes", schema = "dbo")
public class RoomType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "RoomTypeID", nullable = false)
    private Integer roomTypeId;

    @Nationalized
    @Column(name = "RoomTypeName", nullable = false, length = 100)
    private String roomTypeName;

    @Nationalized
    @Column(name = "Description", length = 255)
    private String description;

    @ColumnDefault("1")
    @Column(name = "IsActive")
    private Boolean active;
}
