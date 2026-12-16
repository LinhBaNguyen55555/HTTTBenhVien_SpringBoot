package com.benhvien.htttbenhvien.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@EqualsAndHashCode
@Embeddable
public class PrescriptionDetailId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "PrescriptionID", nullable = false)
    private Integer prescriptionId;

    @Column(name = "MedicineID", nullable = false)
    private Integer medicineId;
}
