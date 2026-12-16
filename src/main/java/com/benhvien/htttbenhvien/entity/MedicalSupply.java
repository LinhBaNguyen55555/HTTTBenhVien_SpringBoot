package com.benhvien.htttbenhvien.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.Nationalized;

@Getter
@Setter
@Entity
@DynamicInsert
@Table(name = "MedicalSupplies", schema = "dbo")
public class MedicalSupply {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "SupplyID", nullable = false)
    private Integer supplyId;

    @Nationalized
    @Column(name = "SupplyName", nullable = false, length = 200)
    private String supplyName;

    @Nationalized
    @Column(name = "Unit", length = 50)
    private String unit;

    @ColumnDefault("0")
    @Column(name = "StockQuantity")
    private Integer stockQuantity;

    @Column(name = "UnitPrice", precision = 12, scale = 0)
    private BigDecimal unitPrice;

    @Column(name = "ExpiryDate")
    private LocalDate expiryDate;

    @Nationalized
    @Column(name = "Supplier", length = 200)
    private String supplier;

    @ColumnDefault("1")
    @Column(name = "IsActive")
    private Boolean active;
}
