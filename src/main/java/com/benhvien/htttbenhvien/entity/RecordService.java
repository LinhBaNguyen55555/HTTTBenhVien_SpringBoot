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
import org.hibernate.annotations.Nationalized;

@Getter
@Setter
@Entity
@Table(name = "RecordServices", schema = "dbo")
public class RecordService {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "RS_ID", nullable = false)
    private Integer rsId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "RecordID", nullable = false)
    private MedicalRecord record;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ServiceID", nullable = false)
    private MedicalService service;

    @Column(name = "DoctorID", nullable = false)
    private Integer doctorId;

    @Nationalized
    @Column(name = "ResultValue", columnDefinition = "nvarchar(max)")
    private String resultValue;

    @Column(name = "ExecuteDate", columnDefinition = "datetime")
    private LocalDateTime executeDate;

    @Nationalized
    @Column(name = "Status", length = 50)
    private String status;

    @Nationalized
    @Column(name = "ResultImages", columnDefinition = "nvarchar(max)")
    private String resultImages;
}
