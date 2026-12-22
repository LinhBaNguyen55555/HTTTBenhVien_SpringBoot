package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.catalog.CatalogField;
import com.benhvien.htttbenhvien.dto.request.CatalogQuery;
import com.benhvien.htttbenhvien.dto.response.CatalogOption;
import com.benhvien.htttbenhvien.dto.response.CatalogPage;
import com.benhvien.htttbenhvien.dto.response.CatalogRelated;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import static java.util.stream.Collectors.joining;

@Repository
@RequiredArgsConstructor
public class CatalogRepository {
    private final JdbcClient jdbc;

    private static final int PAGE_SIZE = 40;

    // Identifiers and joins come only from the catalog definitions. Form values are bound parameters.
    private String projection(Catalog c) {
        StringBuilder columns = new StringBuilder("SELECT t.*");
        StringBuilder from = new StringBuilder(" FROM dbo." + c.table + " t");
        if (c == Catalog.DEPARTMENT) {
            columns.append(", (SELECT COUNT(*) FROM dbo.Employees e WHERE e.DeptID=t.DeptID) AS employeeCount")
                    .append(", (SELECT COUNT(*) FROM dbo.Rooms r WHERE r.DeptID=t.DeptID) AS roomCount");
        }
        for (CatalogField field : c.fields) {
            var source = field.lookup();
            if (source == null) continue;
            String alias = "ref" + field.name();
            from.append(" LEFT JOIN dbo.").append(source.table).append(" ").append(alias)
                    .append(" ON ").append(alias).append(".").append(source.key).append("=t.").append(field.name());
            if (source == CatalogField.Lookup.ROOM) {
                from.append(" LEFT JOIN dbo.Departments roomDept ON roomDept.DeptID=").append(alias).append(".DeptID");
                columns.append(", CONCAT(").append(alias).append(".RoomNumber, N' · ', roomDept.DeptName)");
            } else {
                columns.append(", ").append(alias).append(".").append(source.label);
            }
            columns.append(" AS ").append(field.name()).append("Label");
        }
        return columns.append(from).toString();
    }

    public CatalogPage list(Catalog c, CatalogQuery query) {
        String search = query.search();
        String filter = query.filter();
        List<String> conditions = new ArrayList<>();
        Map<String,Object> params = new LinkedHashMap<>();
        if (!search.isBlank()) {
            conditions.add(c.search.stream().map(col -> "CHARINDEX(:search, t." + col + ") > 0").collect(joining(" OR ", "(", ")")));
            params.put("search", search.strip());
        }
        if (c.hasStock() && !filter.isEmpty()) {
            conditions.add(switch (filter) {
                case "low" -> "t.StockQuantity BETWEEN 1 AND 20";
                case "out" -> "t.StockQuantity = 0";
                case "expired" -> "t.ExpiryDate < CONVERT(date,GETDATE())";
                default -> throw new IllegalArgumentException("Bộ lọc tồn kho không hợp lệ");
            });
        } else if (c == Catalog.ICD && !filter.isEmpty()) {
            conditions.add("t.Chapter = :chapter");
            params.put("chapter", filter);
        }
        String where = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        String summaryColumns = switch (c) {
            case BED -> ", COUNT(CASE WHEN IsOccupied=1 THEN 1 END) AS [Đang sử dụng], COUNT(CASE WHEN ISNULL(IsOccupied,0)=0 THEN 1 END) AS [Trống]";
            case EMPLOYEE -> ", COUNT(CASE WHEN JobTitle=N'Bác sĩ' THEN 1 END) AS [Bác sĩ], COUNT(CASE WHEN JobTitle IN (N'Y tá',N'Điều dưỡng') THEN 1 END) AS [Y tá và điều dưỡng]";
            case MEDICINE, SUPPLY -> ", COUNT(CASE WHEN IsActive=1 THEN 1 END) AS [Đang hoạt động], COUNT(CASE WHEN StockQuantity BETWEEN 1 AND 20 THEN 1 END) AS [Sắp hết], COUNT(CASE WHEN StockQuantity=0 THEN 1 END) AS [Hết hàng]";
            case SERVICE -> ", COALESCE(MIN(BasePrice),0) AS [Giá thấp nhất (đ)], COALESCE(MAX(BasePrice),0) AS [Giá cao nhất (đ)]";
            default -> "";
        };
        var summary = new LinkedHashMap<>(jdbc.sql("SELECT COUNT(*) AS total" + summaryColumns + " FROM dbo." + c.table + " t" + where)
                .params(params).query().singleRow());
        int total = ((Number) summary.remove("total")).intValue();
        int pages = Math.max(1, (int) Math.ceil((double) total / PAGE_SIZE));
        int page = Math.clamp(query.requestedPage(), 1, pages);
        String order = " ORDER BY t." + c.order + (c.key.equals(c.order) ? "" : ", t." + c.key);
        var rows = jdbc.sql(projection(c) + where + order + " OFFSET :offset ROWS FETCH NEXT 40 ROWS ONLY")
                .params(params).param("offset", (page - 1) * PAGE_SIZE).query().listOfRows();
        return new CatalogPage(rows, page, pages, total, summary);
    }

    public List<String> chapters() {
        return jdbc.sql("SELECT DISTINCT Chapter FROM dbo.ICD_Dictionary WHERE Chapter IS NOT NULL AND Chapter <> '' ORDER BY Chapter")
                .query(String.class).list();
    }

    public Map<String,List<CatalogOption>> options(Catalog c) {
        Map<String,List<CatalogOption>> result = new LinkedHashMap<>();
        for (CatalogField field : c.fields) {
            var s = field.lookup();
            if (s == null) continue;
            String sql = s == CatalogField.Lookup.ROOM
                    ? "SELECT r.RoomID, CONCAT(r.RoomNumber, N' (Khoa ', d.DeptName, N')') FROM dbo.Rooms r LEFT JOIN dbo.Departments d ON d.DeptID=r.DeptID ORDER BY d.DeptName,r.RoomNumber"
                    : "SELECT " + s.key + ", " + s.label + " FROM dbo." + s.table + " ORDER BY " + s.label;
            result.put(field.name(), jdbc.sql(sql).query((rs,i) -> new CatalogOption(rs.getString(1), rs.getString(2))).list());
        }
        return result;
    }

    public Optional<Map<String,Object>> find(Catalog c, String id) {
        return one(projection(c) + " WHERE t." + c.key + "=:id", c.id(id));
    }

    public Optional<Map<String,Object>> findForUpdate(Catalog c, String id) {
        return one("SELECT * FROM dbo." + c.table + " WITH (UPDLOCK,HOLDLOCK) WHERE " + c.key + "=:id", c.id(id));
    }

    private Optional<Map<String,Object>> one(String sql, Object id) {
        return jdbc.sql(sql).param("id", id).query().listOfRows().stream().findFirst();
    }

    public List<CatalogRelated> related(Catalog c, String id) {
        Object key = c.id(id);
        return switch (c) {
            case DEPARTMENT -> List.of(
                    group("Nhân viên trong khoa", "SELECT CONCAT(FullName,N' · ',JobTitle) FROM dbo.Employees WHERE DeptID=:id ORDER BY FullName", key),
                    group("Phòng trong khoa", "SELECT CONCAT(r.RoomNumber,N' · ',rt.RoomTypeName) FROM dbo.Rooms r LEFT JOIN dbo.RoomTypes rt ON rt.RoomTypeID=r.RoomTypeID WHERE DeptID=:id ORDER BY RoomNumber", key));
            case ROOM -> List.of(group("Giường trong phòng", "SELECT CONCAT(BedNumber, CASE WHEN IsOccupied=1 THEN N' · Đang sử dụng' ELSE N' · Trống' END) FROM dbo.Beds WHERE RoomID=:id ORDER BY BedNumber", key));
            case MEDICINE -> List.of(group("Số dòng đơn thuốc đã sử dụng", "SELECT COUNT(*) FROM dbo.PrescriptionDetails WHERE MedicineID=:id", key));
            case SERVICE -> List.of(group("Số lượt chỉ định", "SELECT COUNT(*) FROM dbo.RecordServices WHERE ServiceID=:id", key));
            case ICD -> List.of(group("Số bệnh án đã sử dụng", "SELECT COUNT(*) FROM dbo.MedicalRecords WHERE ICD_Code=:id", key));
            default -> List.of();
        };
    }

    private CatalogRelated group(String title, String sql, Object id) {
        return new CatalogRelated(title, jdbc.sql(sql).param("id", id).query(String.class).list());
    }

    public String persist(Catalog c, String id, Map<String,Object> values) {
        var allowed = c.fields.stream().map(CatalogField::name).toList();
        if (!allowed.containsAll(values.keySet()) || (id != null && values.containsKey(c.key))) {
            throw new IllegalArgumentException("Trường danh mục không hợp lệ.");
        }
        if (id == null) {
            String columns = String.join(", ", values.keySet());
            String binds = values.keySet().stream().map(k -> ":" + k).collect(joining(", "));
            return jdbc.sql("INSERT INTO dbo." + c.table + " (" + columns + ") OUTPUT inserted." + c.key + " VALUES (" + binds + ")")
                    .params(values).query(String.class).single();
        }
        String assignments = values.keySet().stream().map(k -> k + "=:" + k).collect(joining(", "));
        jdbc.sql("UPDATE dbo." + c.table + " SET " + assignments + " WHERE " + c.key + "=:recordId")
                .params(values).param("recordId", c.id(id)).update();
        return id;
    }

    public int employeeReferences(String id) {
        return jdbc.sql("SELECT (SELECT COUNT(*) FROM dbo.Prescriptions WHERE DoctorID=:id) + (SELECT COUNT(*) FROM dbo.RecordServices WHERE DoctorID=:id)")
                    .param("id", Catalog.EMPLOYEE.id(id)).query(Integer.class).single();
    }

    public int clinicalUses(Catalog c, String id) {
        String sql = switch (c) {
            case MEDICINE -> "SELECT COUNT(*) FROM dbo.PrescriptionDetails WHERE MedicineID=:id";
            case SERVICE -> "SELECT COUNT(*) FROM dbo.RecordServices WHERE ServiceID=:id";
            default -> throw new IllegalArgumentException(c.name());
        };
        return jdbc.sql(sql).param("id", c.id(id)).query(Integer.class).single();
    }

    public int invoiceUses(Catalog c, String id) {
        return jdbc.sql("SELECT COUNT(*) FROM dbo.InvoiceDetails WHERE ItemID=:id AND ItemType=:type")
                    .param("id", c.id(id)).param("type", c == Catalog.MEDICINE ? "Thuốc" : "Dịch vụ").query(Integer.class).single();
    }

    public void delete(Catalog c, String id) {
        jdbc.sql("DELETE FROM dbo." + c.table + " WHERE " + c.key + "=:id").param("id", c.id(id)).update();
    }

    public void toggleIcd(String id) {
        jdbc.sql("UPDATE dbo.ICD_Dictionary SET IsActive=CASE WHEN ISNULL(IsActive,1)=1 THEN 0 ELSE 1 END WHERE ICD_Code=:id")
                .param("id", id).update();
    }
}
