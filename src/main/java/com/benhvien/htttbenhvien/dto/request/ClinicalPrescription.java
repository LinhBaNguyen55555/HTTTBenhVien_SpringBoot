package com.benhvien.htttbenhvien.dto.request;

import java.util.List;

public record ClinicalPrescription(Integer id, List<Integer> medicines, List<Integer> quantities,
                                   List<String> dosages, boolean delete) {
    public static ClinicalPrescription removal(int id) {
        return new ClinicalPrescription(id, List.of(), List.of(), List.of(), true);
    }
}
