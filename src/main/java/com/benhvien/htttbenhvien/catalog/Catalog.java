package com.benhvien.htttbenhvien.catalog;

import com.benhvien.htttbenhvien.catalog.CatalogField.Lookup;
import com.benhvien.htttbenhvien.security.Workspace;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static com.benhvien.htttbenhvien.catalog.CatalogField.Kind.*;
import static com.benhvien.htttbenhvien.catalog.CatalogField.field;
import static com.benhvien.htttbenhvien.catalog.CatalogField.reference;
import static com.benhvien.htttbenhvien.catalog.CatalogField.text;

public enum Catalog {
    DEPARTMENT("khoa", "Khoa", "Departments", "DeptID", "DeptName", List.of("DeptName"),
            text("DeptName", "Tên khoa", 100, true), reference("DeptTypeID", "Loại khoa", Lookup.DEPT_TYPE),
            text("Location", "Vị trí", 100, true)),
    ROOM("phong", "Phòng", "Rooms", "RoomID", "RoomNumber", List.of("RoomNumber"),
            text("RoomNumber", "Số phòng", 20, true), reference("DeptID", "Khoa", Lookup.DEPARTMENT),
            reference("RoomTypeID", "Loại phòng", Lookup.ROOM_TYPE)),
    BED("giuong", "Giường", "Beds", "BedID", "BedNumber", List.of("BedNumber"),
            text("BedNumber", "Số giường", 20, true), reference("RoomID", "Phòng", Lookup.ROOM),
            field("PricePerDay", "Giá mỗi ngày (đ)", PRICE, false, 0), field("IsOccupied", "Đang sử dụng", FLAG, false, 0)),
    EMPLOYEE("nhan-vien", "Nhân viên", "Employees", "EmpID", "FullName", List.of("FullName", "JobTitle"),
            text("FullName", "Họ tên", 100, true), text("JobTitle", "Chức vụ", 50, true),
            reference("DeptID", "Khoa", Lookup.DEPARTMENT), field("Gender", "Giới tính", GENDER, false, 0),
            text("AcademicTitle", "Học hàm, học vị", 100, false), text("Specialty", "Chuyên môn", 100, false),
            text("Phone", "Điện thoại", 15, false), field("Email", "Email", EMAIL, false, 100),
            field("AvatarUrl", "Ảnh nhân viên", IMAGE, false, 255)),
    MEDICINE("thuoc", "Thuốc", "Medicines", "MedicineID", "MedicineName", List.of("MedicineName", "MedicineCode", "ActiveIngredient"),
            text("MedicineName", "Tên thuốc", 150, true), text("MedicineCode", "Mã thuốc", 50, false),
            text("Unit", "Đơn vị", 20, false), field("Price", "Giá bán (đ)", PRICE, true, 0),
            field("StockQuantity", "Số lượng tồn", NUMBER, true, 0), field("ExpiryDate", "Hạn dùng", DATE, false, 0),
            text("ActiveIngredient", "Hoạt chất", 255, false), field("Description", "Mô tả", NOTES, false, 500),
            field("IsActive", "Đang kinh doanh", FLAG, false, 0), field("ImageUrl", "Ảnh thuốc", IMAGE, false, 255)),
    SUPPLY("vat-tu", "Vật tư y tế", "MedicalSupplies", "SupplyID", "SupplyName", List.of("SupplyName", "Supplier"),
            text("SupplyName", "Tên vật tư", 200, true), text("Unit", "Đơn vị", 50, false),
            field("StockQuantity", "Số lượng tồn", NUMBER, false, 0), field("UnitPrice", "Đơn giá (đ)", DONG, false, 0),
            field("ExpiryDate", "Hạn dùng", DATE, false, 0), text("Supplier", "Nhà cung cấp", 200, false),
            field("IsActive", "Đang sử dụng", FLAG, false, 0)),
    SERVICE("dich-vu", "Dịch vụ y tế", "MedicalServices", "ServiceID", "ServiceName", List.of("ServiceName", "Description"),
            text("ServiceName", "Tên dịch vụ", 150, true), field("BasePrice", "Giá dịch vụ (đ)", PRICE, true, 0),
            field("Description", "Mô tả", NOTES, false, 255)),
    ICD("icd", "Danh mục ICD", "ICD_Dictionary", "ICD_Code", "ICD_Code", List.of("ICD_Code", "DiseaseName"),
            text("ICD_Code", "Mã ICD", 10, true), text("DiseaseName", "Tên bệnh", 255, true),
            text("Chapter", "Chương", 150, false), field("IsActive", "Đang sử dụng", FLAG, false, 0));

    public final String slug, label, table, key, order;
    public final List<String> search;
    public final List<CatalogField> fields;
    Catalog(String slug, String label, String table, String key, String order, List<String> search, CatalogField... fields) {
        this.slug = slug;
        this.label = label;
        this.table = table;
        this.key = key;
        this.order = order;
        this.search = search;
        this.fields = List.of(fields);
    }

    public String path() { return "/danh-muc/" + slug; }
    public boolean hasStock() { return this == MEDICINE || this == SUPPLY; }
    public boolean hasImage() { return this == MEDICINE || this == EMPLOYEE; }
    public List<String> suggestions(String field) {
        if (this == EMPLOYEE && field.equals("JobTitle"))
            return List.of("Bác sĩ", "Y tá", "Điều dưỡng", "Kỹ thuật viên", "Nhân viên hành chính");
        if (field.equals("Unit") && this == MEDICINE)
            return List.of("Viên", "Vỉ", "Hộp", "Chai", "Ống", "Gói", "Tuýp", "Lọ");
        if (field.equals("Unit") && this == SUPPLY)
            return List.of("Cái", "Hộp", "Gói", "Cuộn", "Bộ", "Chai", "Đôi", "Chiếc", "Túi", "Thùng");
        return List.of();
    }
    public boolean visibleTo(Workspace role) {
        return role == Workspace.ADMIN || (role == Workspace.PHARMACY && hasStock())
                || (role == Workspace.LAB && this == SERVICE);
    }

    public List<CatalogField> listFields() {
        if (hasStock()) return fields.stream().filter(f -> f.kind() != IMAGE && f.kind() != NOTES).toList();
        if (this == EMPLOYEE) return fields.stream().filter(f -> List.of("FullName","JobTitle","DeptID","Specialty","Phone").contains(f.name())).toList();
        return fields.subList(0, Math.min(4, fields.size()));
    }

    static Catalog find(String slug) {
        return Arrays.stream(values()).filter(c -> c.slug.equals(slug)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public Object id(String value) {
        if (this == ICD && !value.isBlank() && value.length() <= 10) return value;
        if (this != ICD) {
            try { return Integer.valueOf(value); } catch (NumberFormatException ignored) {}
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
