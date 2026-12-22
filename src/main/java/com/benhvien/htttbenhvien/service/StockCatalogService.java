package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.dto.response.InventoryAlerts;
import com.benhvien.htttbenhvien.dto.response.StockPage;
import com.benhvien.htttbenhvien.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StockCatalogService {
    private final StockRepository repository;

    public StockPage stock(Catalog catalog, String search, String filter) {
        var rows = repository.stock(catalog, search, filter);
        if (rows.isEmpty()) return new StockPage(rows, 0, 0, 0);
        var counts = rows.getFirst();
        return new StockPage(rows, counts.activeCount(), counts.outCount(), counts.lowCount());
    }

    public StockPage.Expiry stockDetails(Catalog catalog, String id) {
        return repository.stockDetails(catalog, id);
    }

    public int medicineUses(String id) {
        return repository.medicineUses(id);
    }

    public InventoryAlerts inventoryAlerts() {
        return repository.inventoryAlerts();
    }
}
