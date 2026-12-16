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
import org.hibernate.annotations.Nationalized;

@Getter
@Setter
@Entity
@Table(name = "Medicines", schema = "dbo")
public class Medicine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "MedicineID", nullable = false)
    private Integer medicineId;

    @Nationalized
    @Column(name = "MedicineName", nullable = false, length = 150)
    private String medicineName;

    @Nationalized
    @Column(name = "Unit", length = 20)
    private String unit;

    @Column(name = "Price", nullable = false, precision = 18, scale = 2)
    private BigDecimal price;

    @Column(name = "StockQuantity", nullable = false)
    private Integer stockQuantity;

    @Column(name = "ExpiryDate")
    private LocalDate expiryDate;

    @Column(name = "ImageUrl", length = 255)
    private String imageUrl;

    @Nationalized
    @Column(name = "MedicineCode", length = 50)
    private String medicineCode;

    @Nationalized
    @Column(name = "ActiveIngredient", length = 255)
    private String activeIngredient;

    @Nationalized
    @Column(name = "Description", length = 500)
    private String description;

    @Column(name = "IsActive")
    private Boolean active;
}
