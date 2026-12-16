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
@Table(name = "Appointments", schema = "dbo")
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "AppID", nullable = false)
    private Integer appId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "PatientID", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "DoctorID")
    private Employee doctor;

    @Column(name = "AppDate", nullable = false, columnDefinition = "datetime")
    private LocalDateTime appDate;

    @Nationalized
    @Column(name = "Reason", length = 255)
    private String reason;

    @Nationalized
    @ColumnDefault("'New'")
    @Column(name = "Status", length = 50)
    private String status;

    @Column(name = "CreatedDate", columnDefinition = "datetime")
    private LocalDateTime createdDate;

    @Nationalized
    @Column(name = "TimeSlot", length = 50)
    private String timeSlot;

    @Nationalized
    @Column(name = "Notes", length = 255)
    private String notes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ScheduleID")
    private DoctorSchedule schedule;
}
