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
import jakarta.persistence.UniqueConstraint;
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
@Table(name = "DoctorSchedules", schema = "dbo", uniqueConstraints =
        @UniqueConstraint(name = "UQ_Doctor_Date_Shift", columnNames = {"DoctorID", "WorkDate", "ShiftType"}))
public class DoctorSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ScheduleID", nullable = false)
    private Integer scheduleId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "DoctorID", nullable = false)
    private Employee doctor;

    @Column(name = "WorkDate", nullable = false)
    private LocalDate workDate;

    @Nationalized
    @Column(name = "ShiftType", nullable = false, length = 50)
    private String shiftType;

    @ColumnDefault("20")
    @Column(name = "MaxAppointments")
    private Integer maxAppointments;

    @ColumnDefault("1")
    @Column(name = "IsAvailable")
    private Boolean available;

    @Nationalized
    @Column(name = "Notes", length = 255)
    private String notes;
}
