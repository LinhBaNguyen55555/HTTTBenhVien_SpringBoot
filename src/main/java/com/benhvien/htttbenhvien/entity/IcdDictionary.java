package com.benhvien.htttbenhvien.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "ICD_Dictionary", schema = "dbo")
public class IcdDictionary {

    @Id
    @Column(name = "ICD_Code", nullable = false, length = 10)
    private String icdCode;

    @Nationalized
    @Column(name = "DiseaseName", nullable = false, length = 255)
    private String diseaseName;

    @Nationalized
    @Column(name = "Chapter", length = 150)
    private String chapter;

    @ColumnDefault("1")
    @Column(name = "IsActive")
    private Boolean active;
}
