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
@Table(name = "Contacts", schema = "dbo")
public class Contact {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ContactID", nullable = false)
    private Integer contactId;

    @Nationalized
    @Column(name = "FullName", nullable = false, length = 100)
    private String fullName;

    @Column(name = "Email", length = 100)
    private String email;

    @Column(name = "Phone", nullable = false, length = 15)
    private String phone;

    @Nationalized
    @Column(name = "Subject", nullable = false, length = 200)
    private String subject;

    @Nationalized
    @Column(name = "MessageContent", nullable = false, columnDefinition = "nvarchar(max)")
    private String messageContent;

    @ColumnDefault("getdate()")
    @Column(name = "SubmitDate", columnDefinition = "datetime")
    private LocalDateTime submitDate;

    @Nationalized
    @ColumnDefault("'New'")
    @Column(name = "Status", length = 50)
    private String status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ResolvedBy")
    private Employee resolvedBy;

    @Nationalized
    @Column(name = "ResolveNote", columnDefinition = "nvarchar(max)")
    private String resolveNote;

    @Column(name = "ResolvedDate", columnDefinition = "datetime")
    private LocalDateTime resolvedDate;
}
