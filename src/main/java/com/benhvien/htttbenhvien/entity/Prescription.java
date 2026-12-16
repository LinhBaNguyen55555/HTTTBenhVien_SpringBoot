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
@Table(name = "Prescriptions", schema = "dbo")
public class Prescription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "PrescriptionID", nullable = false)
    private Integer prescriptionId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "RecordID", nullable = false)
    private MedicalRecord record;

    @Column(name = "DoctorID", nullable = false)
    private Integer doctorId;

    @ColumnDefault("getdate()")
    @Column(name = "CreateDate", columnDefinition = "datetime")
    private LocalDateTime createDate;

    @Nationalized
    @Column(name = "Note", length = 255)
    private String note;

    @Nationalized
    @Column(name = "Status", length = 50)
    private String status;
}
