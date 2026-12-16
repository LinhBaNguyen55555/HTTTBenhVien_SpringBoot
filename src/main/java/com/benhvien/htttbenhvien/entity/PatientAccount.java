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
@Table(name = "PatientAccounts", schema = "dbo")
public class PatientAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "AccId", nullable = false)
    private Integer accId;

    @Nationalized
    @Column(name = "PhoneNumber", nullable = false, unique = true, length = 15)
    private String phoneNumber;

    @Nationalized
    @Column(name = "Password", nullable = false, columnDefinition = "nvarchar(max)")
    private String password;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "PatientId", nullable = false)
    private Patient patient;

    @ColumnDefault("getdate()")
    @Column(name = "CreatedDate", columnDefinition = "datetime")
    private LocalDateTime createdDate;

    @ColumnDefault("1")
    @Column(name = "IsActive")
    private Boolean active;
}
