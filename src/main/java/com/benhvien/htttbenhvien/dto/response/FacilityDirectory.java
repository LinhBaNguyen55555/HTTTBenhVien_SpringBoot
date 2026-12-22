package com.benhvien.htttbenhvien.dto.response;

import java.util.List;

/** Data for hospital departments, rooms, beds and employees. */
public final class FacilityDirectory {
    private FacilityDirectory() {}

    public record Departments(List<DepartmentRow> rows, List<CatalogOption> types) {}
    public record DepartmentContents(List<DepartmentEmployee> employees, List<DepartmentRoom> rooms) {}
    public record Rooms(List<RoomRow> rows, List<CatalogOption> departments, List<CatalogOption> roomTypes) {}
    public record Beds(List<BedRow> rows, List<CatalogOption> departments, List<CatalogOption> rooms, long occupied) {}
    public record BedLocation(String RoomNumber, String DeptName) {}
    public record Employees(List<EmployeeRow> rows, int doctorCount, int nurseCount) {
        @Override public String toString() { return "Employees[redacted]"; }
    }
}
