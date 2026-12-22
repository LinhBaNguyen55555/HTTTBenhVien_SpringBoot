package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.catalog.CatalogStore;
import com.benhvien.htttbenhvien.dto.response.BedStatus;
import com.benhvien.htttbenhvien.dto.response.FacilityDirectory;
import com.benhvien.htttbenhvien.dto.response.RoomBed;
import com.benhvien.htttbenhvien.repository.FacilityRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FacilityService {
    private final FacilityRepository repository;
    private final CatalogStore store;

    public FacilityDirectory.Departments departments(String search, Integer type) {
        return new FacilityDirectory.Departments(repository.departments(search, type),
                store.options(Catalog.DEPARTMENT).get("DeptTypeID"));
    }

    public FacilityDirectory.DepartmentContents contents(String id) {
        return new FacilityDirectory.DepartmentContents(repository.departmentEmployees(id), repository.departmentRooms(id));
    }

    public FacilityDirectory.Rooms rooms(String search, Integer department, Integer type) {
        var rows = repository.rooms(search, department, type);
        var options = store.options(Catalog.ROOM);
        return new FacilityDirectory.Rooms(rows, options.get("DeptID"), options.get("RoomTypeID"));
    }

    public List<RoomBed> roomBeds(String id) {
        return repository.roomBeds(id);
    }

    public FacilityDirectory.Beds beds(String search, Integer department, Integer room, String status) {
        var rows = repository.beds(search, department, room, status);
        return new FacilityDirectory.Beds(rows, store.options(Catalog.ROOM).get("DeptID"),
                store.options(Catalog.BED).get("RoomID"),
                rows.stream().filter(bed -> Boolean.TRUE.equals(bed.IsOccupied())).count());
    }

    public BedStatus toggleOccupied(int bedId) {
        return repository.toggleOccupied(bedId).stream().findFirst().orElseThrow(DoctorVisitService::missing);
    }

    public FacilityDirectory.BedLocation bedLocation(String id) {
        return repository.bedLocation(id);
    }

    public FacilityDirectory.Employees employees(String search) {
        var rows = repository.employees(search);
        return new FacilityDirectory.Employees(rows, rows.isEmpty() ? 0 : rows.getFirst().doctorCount(),
                rows.isEmpty() ? 0 : rows.getFirst().nurseCount());
    }
}
