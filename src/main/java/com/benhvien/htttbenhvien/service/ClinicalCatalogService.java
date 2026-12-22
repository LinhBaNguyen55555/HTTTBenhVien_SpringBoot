package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.catalog.CatalogStore;
import com.benhvien.htttbenhvien.dto.response.ClinicalDirectory;
import com.benhvien.htttbenhvien.dto.response.IcdRow;
import com.benhvien.htttbenhvien.repository.ClinicalCatalogRepository;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ClinicalCatalogService {
    private final ClinicalCatalogRepository repository;
    private final CatalogStore store;

    public ClinicalDirectory.Services services(String search) {
        var rows = repository.services(search);
        if (rows.isEmpty()) return new ClinicalDirectory.Services(rows, BigDecimal.ZERO, BigDecimal.ZERO);
        return new ClinicalDirectory.Services(rows, rows.getFirst().minPrice(), rows.getFirst().maxPrice());
    }

    public int serviceUses(String id) {
        return repository.serviceUses(id);
    }

    public ClinicalDirectory.Diagnoses diagnoses(String searchString, String chapterFilter) {
        var rows=repository.icdEntries(searchString, chapterFilter);
        var entries = rows.stream().map(row -> new IcdRow(
                (String) row.get("ICD_Code"), (String) row.get("DiseaseName"),
                (String) row.get("Chapter"), (Boolean) row.get("IsActive"),
                store.version(Catalog.ICD, row))).toList();
        return new ClinicalDirectory.Diagnoses(entries, repository.chapters());
    }

    public int icdUses(String code) {
        return repository.icdUses(code);
    }

    public String version(String code, String submitted) {
        return submitted != null ? submitted : store.version(Catalog.ICD, store.get(Catalog.ICD, code));
    }

    public boolean toggleIcd(String code, String submitted) {
        store.toggleIcd(code, version(code, submitted));
        return Boolean.TRUE.equals(store.get(Catalog.ICD, code).get("IsActive"));
    }

    public void deleteIcd(String code, String submitted) {
        if (icdUses(code) > 0) throw new IllegalArgumentException("Mã bệnh đang được sử dụng trong hồ sơ bệnh án.");
        store.delete(Catalog.ICD, code, version(code, submitted));
    }
}
