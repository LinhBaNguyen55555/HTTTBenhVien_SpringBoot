package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import java.io.IOException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class PatientDirectoryService {
    private final JdbcClient db;
    private final PatientProfileEditor photos;
    private static final String VIEW = """
            SELECT p.PatientID,p.PatientCode,p.FullName,p.CitizenID CitizenId,p.BHYT_Code BhytCode,
                   CONVERT(char(10),p.DOB,23) Dob,CONVERT(char(10),p.DOB,103) date,p.Gender,p.Address,p.Phone,p.Email,
                   p.Occupation,p.WorkplaceOrSchool,p.FamilyMedicalHistory,p.PersonalMedicalHistory,p.Notes,p.AvatarUrl
            FROM dbo.Patients p
            """;
    private static final String SCOPE = """
            (:doctor=0 OR EXISTS(SELECT 1 FROM dbo.Appointments a WHERE a.PatientID=p.PatientID AND a.DoctorID=:doctor)
              OR EXISTS(SELECT 1 FROM dbo.MedicalRecords r WHERE r.PatientID=p.PatientID AND r.DoctorID=:doctor))
            """;
    private static final Map<String,Integer> LIMITS = Map.ofEntries(Map.entry("FullName",100),Map.entry("CitizenId",20),
        Map.entry("BhytCode",20),Map.entry("Phone",15),Map.entry("Email",100),Map.entry("Address",255),Map.entry("Notes",500),
        Map.entry("Occupation",200),Map.entry("WorkplaceOrSchool",500));

    public PatientDirectoryService(JdbcClient db, PatientProfileEditor photos) { this.db=db; this.photos=photos; }

    private int doctor(HospitalPrincipal user) {
        if (user.role()!=Workspace.DOCTOR) return 0;
        if (user.employeeId()==null || user.employeeId()<1) throw DoctorVisitService.missing();
        return user.employeeId();
    }

    public List<Map<String,Object>> find(String query,HospitalPrincipal user) {
        return db.sql(VIEW+" WHERE "+SCOPE+"""
                AND (:q='' OR CHARINDEX(:q,p.FullName)>0 OR CHARINDEX(:q,p.CitizenID)>0 OR CHARINDEX(:q,p.PatientCode)>0)
                ORDER BY p.PatientID
                """).param("doctor",doctor(user)).param("q",query).query().listOfRows();
    }

    public Map<String,Object> patient(int id,HospitalPrincipal user) {
        return db.sql(VIEW+" WHERE p.PatientID=:id AND "+SCOPE).param("id",id).param("doctor",doctor(user))
                 .query().listOfRows().stream().findFirst().orElseThrow(DoctorVisitService::missing);
    }

    private void lock(int id,HospitalPrincipal user) {
        if (db.sql("SELECT p.PatientID FROM dbo.Patients p WITH(UPDLOCK,HOLDLOCK) WHERE p.PatientID=:id AND "+SCOPE)
              .param("id",id).param("doctor",doctor(user)).query(Integer.class).list().isEmpty()) throw DoctorVisitService.missing();
    }

    private String nextCode() {
        String prefix="BN"+LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMM"))+"-";
        var existing=new HashSet<>(db.sql("SELECT PatientCode FROM dbo.Patients WITH(UPDLOCK,HOLDLOCK) WHERE PatientCode LIKE ?")
                                    .param(prefix+"%").query(String.class).list());
        int start=ThreadLocalRandom.current().nextInt(9000);
        for (int i=0; i<9000; i++) {
            String code=prefix+(1000+(start+i)%9000);
            if (!existing.contains(code)) return code;
        }
        throw new IllegalArgumentException("Đã hết mã bệnh nhân trong tháng.");
    }

    @Transactional(rollbackFor=IOException.class)
    public void save(Integer id,HospitalPrincipal user,Map<String,String> form,MultipartFile upload) throws IOException {
        if (id!=null) lock(id,user);
        var data=new HashMap<String,Object>();
        for (String key : List.of("FullName","CitizenId","BhytCode","Phone","Email","Address","Notes","Occupation","WorkplaceOrSchool","FamilyMedicalHistory","PersonalMedicalHistory")) {
            String value=Objects.toString(form.get(key),"").strip();
            if (value.length()>LIMITS.getOrDefault(key,Integer.MAX_VALUE)) throw new IllegalArgumentException("Thông tin vượt quá độ dài cho phép.");
            data.put(key,value.isEmpty()?null:value);
        }
        if (data.get("FullName")==null || data.get("CitizenId")==null || data.get("Phone")==null)
            throw new IllegalArgumentException("Vui lòng nhập họ tên, số CCCD và số điện thoại.");
        try { data.put("Dob",LocalDate.parse(form.getOrDefault("Dob",""))); }
        catch(java.time.format.DateTimeParseException ex) { throw new IllegalArgumentException("Vui lòng nhập ngày sinh hợp lệ."); }
        if (!Set.of("true","false").contains(form.getOrDefault("Gender",""))) throw new IllegalArgumentException("Vui lòng chọn giới tính.");
        data.put("Gender",Boolean.parseBoolean(form.get("Gender")));
        if (id==null) {
            id=db.sql("""
                INSERT dbo.Patients(PatientCode,FullName,DOB,Gender,CitizenID,BHYT_Code,Phone,Email,Address,Notes,Occupation,
                                    WorkplaceOrSchool,FamilyMedicalHistory,PersonalMedicalHistory)
                OUTPUT inserted.PatientID VALUES(:code,:FullName,:Dob,:Gender,:CitizenId,:BhytCode,:Phone,:Email,:Address,:Notes,
                                                  :Occupation,:WorkplaceOrSchool,:FamilyMedicalHistory,:PersonalMedicalHistory)
                """).params(data).param("code",nextCode()).query(Integer.class).single();
        } else {
            db.sql("""
                UPDATE dbo.Patients SET FullName=:FullName,DOB=:Dob,Gender=:Gender,CitizenID=:CitizenId,BHYT_Code=:BhytCode,
                       Phone=:Phone,Email=:Email,Address=:Address,Notes=:Notes,Occupation=:Occupation,WorkplaceOrSchool=:WorkplaceOrSchool,
                       FamilyMedicalHistory=:FamilyMedicalHistory,PersonalMedicalHistory=:PersonalMedicalHistory WHERE PatientID=:id
                """).params(data).param("id",id).update();
        }
        boolean hasPhoto=upload!=null && !upload.isEmpty();
        if (hasPhoto || Boolean.parseBoolean(form.get("RemoveAvatar"))) {
            String photo=hasPhoto?photos.savePhoto(id,upload):null;
            db.sql("UPDATE dbo.Patients SET AvatarUrl=:photo WHERE PatientID=:id").param("photo",photo).param("id",id).update();
        }
    }

    @Transactional
    public void delete(int id,HospitalPrincipal user) {
        lock(id,user);
        db.sql("DELETE dbo.Patients WHERE PatientID=?").param(id).update();
    }
}
