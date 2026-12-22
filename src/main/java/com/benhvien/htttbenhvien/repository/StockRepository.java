package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.dto.response.InventoryAlerts;
import com.benhvien.htttbenhvien.dto.response.StockPage;
import com.benhvien.htttbenhvien.dto.response.StockRow;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class StockRepository {
    private final JdbcClient db;

    private static final String EXPIRY="CONVERT(char(10),ExpiryDate,103) expiryText,CAST(CASE WHEN ExpiryDate<CONVERT(date,GETDATE()) THEN 1 ELSE 0 END AS bit) expired";

    public List<? extends StockRow> stock(Catalog catalog, String searchString, String stockFilter) {
        String filter=switch(stockFilter){
            case "low" -> " AND StockQuantity BETWEEN 1 AND 20";
            case "out" -> " AND StockQuantity=0";
            case "expired" -> " AND ExpiryDate<CONVERT(date,GETDATE())";
            default -> "";
        };
        String search=catalog.search.stream().map(field->"CHARINDEX(:q,"+field+")>0").collect(Collectors.joining(" OR "));
        String query="""
            SELECT *, %s,
                   COUNT(CASE WHEN IsActive=1 THEN 1 END) OVER() activeCount,
                   COUNT(CASE WHEN StockQuantity=0 THEN 1 END) OVER() outCount,
                   COUNT(CASE WHEN StockQuantity BETWEEN 1 AND 20 THEN 1 END) OVER() lowCount
            FROM dbo.%s WHERE (:q='' OR %s)%s ORDER BY %s,%s
            """.formatted(EXPIRY,catalog.table,search,filter,catalog.order,catalog.key);
        var statement = db.sql(query).param("q", searchString);
        return switch (catalog) {
            case MEDICINE -> statement.query(StockRow.Medicine.class).list();
            case SUPPLY -> statement.query(StockRow.Supply.class).list();
            default -> throw new IllegalArgumentException(catalog.name());
        };
    }

    public StockPage.Expiry stockDetails(Catalog catalog, String id) {
        return db.sql("SELECT "+EXPIRY+" FROM dbo."+catalog.table+" WHERE "+catalog.key+"=?").param(id).query(StockPage.Expiry.class).single();
    }

    public int medicineUses(String id) {
        return db.sql("SELECT COUNT(*) FROM dbo.PrescriptionDetails WHERE MedicineID=?").param(id).query(Integer.class).single();
    }

    public InventoryAlerts inventoryAlerts() {
        return db.sql("""
            SELECT COUNT(CASE WHEN StockQuantity=0 THEN 1 END) depleted,
                   COUNT(CASE WHEN StockQuantity BETWEEN 1 AND 20 THEN 1 END) low,
                   COUNT(CASE WHEN ExpiryDate<GETDATE() THEN 1 END) expired
            FROM dbo.Medicines
            """).query(InventoryAlerts.class).single();
    }
}
