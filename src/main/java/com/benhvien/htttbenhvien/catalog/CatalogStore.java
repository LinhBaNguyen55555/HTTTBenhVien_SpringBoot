package com.benhvien.htttbenhvien.catalog;

import static java.util.stream.Collectors.joining;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CatalogStore {
    private static final int PAGE_SIZE = 40;
    private final JdbcClient jdbc;
    private final CatalogImages images;

    CatalogStore(JdbcClient jdbc, CatalogImages images) {
        this.jdbc = jdbc;
        this.images = images;
    }

    public record Page(List<Map<String,Object>> rows, int number, int pages, int total, Map<String,Object> summary) {}
    public record Option(String value, String label) {}
    public record Related(String title, List<String> lines) {}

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

    Page list(Catalog c, String search, String filter, int requestedPage) {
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
                default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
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
        int page = Math.clamp(requestedPage, 1, pages);
        String order = " ORDER BY t." + c.order + (c.key.equals(c.order) ? "" : ", t." + c.key);
        var rows = jdbc.sql(projection(c) + where + order + " OFFSET :offset ROWS FETCH NEXT 40 ROWS ONLY")
                .params(params).param("offset", (page - 1) * PAGE_SIZE).query().listOfRows();
        return new Page(rows, page, pages, total, summary);
    }

    List<String> chapters() {
        return jdbc.sql("SELECT DISTINCT Chapter FROM dbo.ICD_Dictionary WHERE Chapter IS NOT NULL AND Chapter <> '' ORDER BY Chapter")
                .query(String.class).list();
    }

    public Map<String,List<Option>> options(Catalog c) {
        Map<String,List<Option>> result = new LinkedHashMap<>();
        for (CatalogField field : c.fields) {
            var s = field.lookup();
            if (s == null) continue;
            String sql = s == CatalogField.Lookup.ROOM
                    ? "SELECT r.RoomID, CONCAT(r.RoomNumber, N' (Khoa ', d.DeptName, N')') FROM dbo.Rooms r LEFT JOIN dbo.Departments d ON d.DeptID=r.DeptID ORDER BY d.DeptName,r.RoomNumber"
                    : "SELECT " + s.key + ", " + s.label + " FROM dbo." + s.table + " ORDER BY " + s.label;
            result.put(field.name(), jdbc.sql(sql).query((rs,i) -> new Option(rs.getString(1), rs.getString(2))).list());
        }
        return result;
    }

    public Map<String,Object> get(Catalog c, String id) {
        return one(projection(c) + " WHERE t." + c.key + "=:id", c.id(id));
    }

    private Map<String,Object> one(String sql, Object id) {
        var rows = jdbc.sql(sql).param("id", id).query().listOfRows();
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return rows.getFirst();
    }

    List<Related> related(Catalog c, String id) {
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

    private Related group(String title, String sql, Object id) {
        return new Related(title, jdbc.sql(sql).param("id", id).query(String.class).list());
    }

    public String version(Catalog c, Map<String,Object> row) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            List<Object> values = new ArrayList<>();
            values.add(row.get(c.key));
            for (var f : c.fields) values.add(row.get(f.name()));
            for (Object value : values) {
                String text = value == null ? "-1:" : value.toString().length() + ":" + value;
                digest.update(text.getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }

    private Map<String,Object> lock(Catalog c, String id, String version) {
        var row = one("SELECT * FROM dbo." + c.table + " WITH (UPDLOCK,HOLDLOCK) WHERE " + c.key + "=:id", c.id(id));
        if (!version(c, row).equals(version)) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Dữ liệu vừa thay đổi. Hãy tải lại trước khi tiếp tục.");
        return row;
    }

    @Transactional
    public String save(Catalog c, String id, String version, Map<String,String> form, MultipartFile image, boolean remove) {
        var previous = id == null ? Map.<String,Object>of() : lock(c, id, version);
        Map<String,Object> values = new LinkedHashMap<>();
        for (var f : c.fields) {
            if (f.kind() == CatalogField.Kind.IMAGE || (id != null && f.name().equals(c.key))) continue;
            Object value = f.parse(form.get(f.name()));
            if (id == null && value == null) {
                if (f.name().equals("IsActive")) value = true;
                if (f.name().equals("IsOccupied")) value = false;
                if (c == Catalog.SUPPLY && f.name().equals("StockQuantity")) value = 0;
            }
            values.put(f.name(), value);
        }
        if (c.hasImage()) {
            String column = c == Catalog.EMPLOYEE ? "AvatarUrl" : "ImageUrl";
            Object value = previous.get(column);
            if (remove && c == Catalog.EMPLOYEE) value = null;
            if (image != null && !image.isEmpty()) value = images.save(c, image);
            values.put(column, value);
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

    @Transactional
    public void delete(Catalog c, String id, String version) {
        lock(c, id, version);
        if (c == Catalog.EMPLOYEE) {
            int references = jdbc.sql("SELECT (SELECT COUNT(*) FROM dbo.Prescriptions WHERE DoctorID=:id) + (SELECT COUNT(*) FROM dbo.RecordServices WHERE DoctorID=:id)")
                    .param("id", c.id(id)).query(Integer.class).single();
            if (references > 0) throw new IllegalArgumentException("Nhân viên này đã lập đơn thuốc hoặc chỉ định dịch vụ.");
        }
        if (c == Catalog.MEDICINE || c == Catalog.SERVICE) {
            String clinicalUse=c==Catalog.MEDICINE
                    ? "SELECT COUNT(*) FROM dbo.PrescriptionDetails WHERE MedicineID=:id"
                    : "SELECT COUNT(*) FROM dbo.RecordServices WHERE ServiceID=:id";
            if (jdbc.sql(clinicalUse).param("id",c.id(id)).query(Integer.class).single()>0)
                throw new IllegalArgumentException(c==Catalog.MEDICINE
                        ? "Không thể xóa thuốc này vì đã được sử dụng trong đơn thuốc!"
                        : "Không thể xóa dịch vụ này vì đã được sử dụng trong bệnh án!");
            int references = jdbc.sql("SELECT COUNT(*) FROM dbo.InvoiceDetails WHERE ItemID=:id AND ItemType=:type")
                    .param("id", c.id(id)).param("type", c == Catalog.MEDICINE ? "Thuốc" : "Dịch vụ").query(Integer.class).single();
            if (references > 0) throw new IllegalArgumentException("Mục này đã có trong hóa đơn.");
        }
        jdbc.sql("DELETE FROM dbo." + c.table + " WHERE " + c.key + "=:id").param("id", c.id(id)).update();
    }

    @Transactional
    public void toggleIcd(String id, String version) {
        lock(Catalog.ICD, id, version);
        jdbc.sql("UPDATE dbo.ICD_Dictionary SET IsActive=CASE WHEN ISNULL(IsActive,1)=1 THEN 0 ELSE 1 END WHERE ICD_Code=:id")
                .param("id", id).update();
    }
}
