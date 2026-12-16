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
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Nationalized;

@Getter
@Setter
@Entity
@Table(name = "Patients", schema = "dbo")
public class Patient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "PatientID", nullable = false)
    private Integer patientId;

    @Nationalized
    @Column(name = "FullName", nullable = false, length = 100)
    private String fullName;

    @Column(name = "DOB", nullable = false)
    private LocalDate dateOfBirth;

    @Column(name = "Gender", nullable = false)
    private Boolean gender;

    @Nationalized
    @Column(name = "Address", length = 255)
    private String address;

    @Column(name = "Phone", length = 15)
    private String phone;

    @Column(name = "BHYT_Code", length = 20)
    private String bhytCode;

    @Column(name = "AvatarUrl", length = 255)
    private String avatarUrl;

    @Nationalized
    @Column(name = "PatientCode", length = 50)
    private String patientCode;

    @Nationalized
    @Column(name = "Email", length = 100)
    private String email;

    @Nationalized
    @Column(name = "Notes", length = 500)
    private String notes;

    @Column(name = "CitizenID", length = 20)
    private String citizenId;

    @Nationalized
    @Column(name = "FamilyMedicalHistory", columnDefinition = "nvarchar(max)")
    private String familyMedicalHistory;

    @Nationalized
    @Column(name = "PersonalMedicalHistory", columnDefinition = "nvarchar(max)")
    private String personalMedicalHistory;

    @Nationalized
    @Column(name = "Occupation", length = 200)
    private String occupation;

    @Nationalized
    @Column(name = "WorkplaceOrSchool", length = 500)
    private String workplaceOrSchool;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "CreatedByPatientId")
    private Patient createdByPatient;
}
