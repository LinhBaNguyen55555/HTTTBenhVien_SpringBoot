package com.benhvien.htttbenhvien.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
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
@Table(name = "Invoices", schema = "dbo")
public class Invoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "InvoiceID", nullable = false)
    private Integer invoiceId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "RecordID", nullable = false, unique = true)
    private MedicalRecord record;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "PatientID", nullable = false)
    private Patient patient;

    @ColumnDefault("0")
    @Column(name = "DiscountAmount", precision = 18, scale = 2)
    private BigDecimal discountAmount;

    @Column(name = "PaymentDate", columnDefinition = "datetime")
    private LocalDateTime paymentDate;

    @Nationalized
    @Column(name = "Status", length = 50)
    private String status;

    @Column(name = "TotalAmount", precision = 18, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "BhytAmount", precision = 18, scale = 2)
    private BigDecimal bhytAmount;

    @Column(name = "PatientAmount", precision = 18, scale = 2)
    private BigDecimal patientAmount;

    @Nationalized
    @Column(name = "PaymentMethod", length = 50)
    private String paymentMethod;

    @Nationalized
    @Column(name = "Notes", length = 500)
    private String notes;
}
