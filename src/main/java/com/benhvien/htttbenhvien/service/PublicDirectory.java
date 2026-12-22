package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.response.*;
import com.benhvien.htttbenhvien.repository.PublicDirectoryRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class PublicDirectory {
    private final PublicDirectoryRepository directory;

    public List<NewsPreview> latestNews() { return directory.latestNews(); }
    public HospitalOverview overview() { return directory.overview(); }
    public List<Specialty> featuredDepartments() { return directory.featuredDepartments(); }
    public List<Specialist> specialists(int id) { return directory.specialists(id); }
    public List<ServicePrice> prices(boolean lab,boolean imaging) { return directory.prices(lab,imaging); }

    public Specialty department(int id) {
        return directory.department(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<Specialty> group(String type,List<String> icons) {
        var rows = directory.departments(type);
        var result = new ArrayList<Specialty>(rows.size());
        for (var row : rows) {
            result.add(new Specialty(row.DeptID(),row.DeptName(),row.Location(),row.DeptTypeName(),
                    icons.get(result.size() % icons.size())));
        }
        return result;
    }

    public List<DoctorCard> doctors(boolean featured) {
        return directory.doctors(featured).stream().map(PublicDirectory::withAvatar).toList();
    }

    public DoctorCard doctor(int id) {
        return directory.doctor(id).map(PublicDirectory::withAvatar)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static DoctorCard withAvatar(PublicDirectoryRepository.Doctor row) {
        var avatar = avatar(row.AvatarUrl(),row.FullName());
        return new DoctorCard(row.EmpID(),row.FullName(),row.Specialty(),row.JobTitle(),row.Phone(),row.Email(),
                row.DeptName(),avatar.initials(),avatar.path());
    }

    // Danh sách lịch hẹn còn dùng các cột riêng của truy vấn lịch khám.
    static Map<String,Object> withAvatar(Map<String,Object> row) {
        var avatar = avatar((String) row.get("AvatarUrl"),(String) row.get("FullName"));
        var result = new LinkedHashMap<>(row);
        result.put("initials",avatar.initials());
        result.put("avatar",avatar.path());
        return result;
    }

    private record Avatar(String initials, String path) {}

    private static Avatar avatar(String name,String displayName) {
        String fullName = java.util.Objects.toString(displayName,"").strip();
        String[] words = fullName.split("\\s+");
        String initials = fullName.isEmpty() ? "D" : words[0].substring(0,1);
        if (words.length > 1) initials += words[words.length-1].substring(0,1);
        String path = null;
        if (name != null && !name.isBlank()) {
            if (name.startsWith("https://") || name.startsWith("http://")) path = name;
            else if (!name.contains("/") && !name.contains("\\") && !name.contains(":"))
                path = "/assets/img/imagedoctor/" + name;
        }
        return new Avatar(initials.toUpperCase(java.util.Locale.ROOT),path);
    }
}
