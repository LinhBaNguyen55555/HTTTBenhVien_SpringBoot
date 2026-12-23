package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.PatientDirectoryRequest;
import com.benhvien.htttbenhvien.dto.response.PatientDirectoryRow;
import com.benhvien.htttbenhvien.repository.PatientDirectoryRepository;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import com.benhvien.htttbenhvien.validation.InputRules;
import java.io.IOException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class PatientDirectoryService {
    private final PatientDirectoryRepository directory;
    private final PatientProfileEditor photos;
    private static final Map<String,Integer> LIMITS = Map.ofEntries(Map.entry("FullName",100),Map.entry("CitizenId",20),
        Map.entry("BhytCode",20),Map.entry("Phone",15),Map.entry("Address",255),Map.entry("Notes",500),
        Map.entry("Occupation",200),Map.entry("WorkplaceOrSchool",500));

    public PatientDirectoryService(PatientDirectoryRepository directory, PatientProfileEditor photos) { this.directory=directory; this.photos=photos; }

    private int doctor(HospitalPrincipal user) {
        if (user.role()!=Workspace.DOCTOR) return 0;
        if (user.employeeId()==null || user.employeeId()<1) throw DoctorVisitService.missing();
        return user.employeeId();
    }

    public List<PatientDirectoryRow> find(String query,HospitalPrincipal user) {
        return directory.find(query, doctor(user));
    }

    public PatientDirectoryRow patient(int id,HospitalPrincipal user) {
        return directory.patient(id, doctor(user)).orElseThrow(DoctorVisitService::missing);
    }

    private void lock(int id,HospitalPrincipal user) {
        if (directory.lock(id, doctor(user)).isEmpty()) throw DoctorVisitService.missing();
    }

    private String nextCode() {
        String prefix="BN"+LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMM"))+"-";
        var existing=new HashSet<>(directory.codes(prefix));
        int start=ThreadLocalRandom.current().nextInt(9000);
        for (int i=0; i<9000; i++) {
            String code=prefix+(1000+(start+i)%9000);
            if (!existing.contains(code)) return code;
        }
        throw new IllegalArgumentException("Đã hết mã bệnh nhân trong tháng.");
    }

    private static String clean(String key, String raw) {
        String value = Objects.toString(raw, "").strip();
        if (value.length() > LIMITS.getOrDefault(key,Integer.MAX_VALUE))
            throw new IllegalArgumentException("Thông tin vượt quá độ dài cho phép.");
        return value.isEmpty() ? null : value;
    }

    @Transactional(rollbackFor=IOException.class)
    public void save(Integer id,HospitalPrincipal user,PatientDirectoryRequest form,MultipartFile upload) throws IOException {
        if (id!=null) lock(id,user);
        var data=new HashMap<String,Object>();
        data.put("FullName", clean("FullName", form.fullName()));
        data.put("CitizenId", clean("CitizenId", form.citizenId()));
        data.put("BhytCode", clean("BhytCode", form.bhytCode()));
        data.put("Phone", InputRules.phone(form.phone()));
        data.put("Email", InputRules.optionalEmail(form.email()));
        data.put("Address", clean("Address", form.address()));
        data.put("Notes", clean("Notes", form.notes()));
        data.put("Occupation", clean("Occupation", form.occupation()));
        data.put("WorkplaceOrSchool", clean("WorkplaceOrSchool", form.workplaceOrSchool()));
        data.put("FamilyMedicalHistory", clean("FamilyMedicalHistory", form.familyMedicalHistory()));
        data.put("PersonalMedicalHistory", clean("PersonalMedicalHistory", form.personalMedicalHistory()));
        if (data.get("FullName")==null || data.get("CitizenId")==null || data.get("Phone")==null)
            throw new IllegalArgumentException("Vui lòng nhập họ tên, số CCCD và số điện thoại.");
        try { data.put("Dob",InputRules.birthDate(LocalDate.parse(form.dob()))); }
        catch(java.time.format.DateTimeParseException ex) { throw new IllegalArgumentException("Vui lòng nhập ngày sinh hợp lệ."); }
        if (!Set.of("true","false").contains(form.gender())) throw new IllegalArgumentException("Vui lòng chọn giới tính.");
        data.put("Gender",Boolean.parseBoolean(form.gender()));
        if (id==null) {
            id=directory.insert(data, nextCode());
        } else {
            directory.update(id, data);
        }
        boolean hasPhoto=upload!=null && !upload.isEmpty();
        if (hasPhoto || form.removeAvatar()) {
            String photo=hasPhoto?photos.savePhoto(id,upload):null;
            directory.updatePhoto(id, photo);
        }
    }

    @Transactional
    public void delete(int id,HospitalPrincipal user) {
        lock(id,user);
        directory.delete(id);
    }
}
