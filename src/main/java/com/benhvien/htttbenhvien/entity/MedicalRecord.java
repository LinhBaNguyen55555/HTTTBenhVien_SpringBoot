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
import java.math.BigDecimal;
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
@Table(name = "MedicalRecords", schema = "dbo")
public class MedicalRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "RecordID", nullable = false)
    private Integer recordId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "PatientID", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "DoctorID", nullable = false)
    private Employee doctor;

    @ColumnDefault("getdate()")
    @Column(name = "VisitDate", columnDefinition = "datetime")
    private LocalDateTime visitDate;

    @Nationalized
    @Column(name = "Symptoms", columnDefinition = "nvarchar(max)")
    private String symptoms;

    @Nationalized
    @Column(name = "Diagnosis", columnDefinition = "nvarchar(max)")
    private String diagnosis;

    @Nationalized
    @Column(name = "Conclusion", columnDefinition = "nvarchar(max)")
    private String conclusion;

    @Nationalized
    @Column(name = "RecordType", length = 50)
    private String recordType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ICD_Code")
    private IcdDictionary icdEntry;

    @Nationalized
    @Column(name = "Notes", length = 500)
    private String notes;

    @Nationalized
    @Column(name = "VitalSigns", columnDefinition = "nvarchar(max)")
    private String vitalSigns;

    @Column(name = "AppointmentID")
    private Integer appointmentId;

    @Column(name = "BloodPressure", length = 10)
    private String bloodPressure;

    @Column(name = "PulseRate")
    private Integer pulseRate;

    @Column(name = "Temperature", precision = 4, scale = 1)
    private BigDecimal temperature;

    @Column(name = "Height")
    private Integer height;

    @Column(name = "Weight", precision = 5, scale = 1)
    private BigDecimal weight;

    @Column(name = "SpO2")
    private Integer spO2;

    @ColumnDefault("0")
    @Column(name = "IsEmergency")
    private Boolean emergency;

    @Column(name = "TriageLevel")
    private Integer triageLevel;

    @Column(name = "TriageTime", columnDefinition = "datetime")
    private LocalDateTime triageTime;

    @Nationalized
    @Column(name = "TriageNotes", length = 1000)
    private String triageNotes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "TargetDeptId")
    private Department targetDepartment;

    @Nationalized
    @Column(name = "AdmissionNotes", length = 1000)
    private String admissionNotes;
}
