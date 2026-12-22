package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.PatientDirectoryRow;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PatientDirectoryRepository {
    private final JdbcClient db;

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

    public List<PatientDirectoryRow> find(String query, int doctor) {
        return db.sql(VIEW+" WHERE "+SCOPE+"""
                AND (:q='' OR CHARINDEX(:q,p.FullName)>0 OR CHARINDEX(:q,p.CitizenID)>0 OR CHARINDEX(:q,p.PatientCode)>0)
                ORDER BY p.PatientID
                """).param("doctor",doctor).param("q",query).query(PatientDirectoryRow.class).list();
    }

    public Optional<PatientDirectoryRow> patient(int id, int doctor) {
        return db.sql(VIEW+" WHERE p.PatientID=:id AND "+SCOPE).param("id",id).param("doctor",doctor)
                 .query(PatientDirectoryRow.class).optional();
    }

    public List<Integer> lock(int id, int doctor) {
        return db.sql("SELECT p.PatientID FROM dbo.Patients p WITH(UPDLOCK,HOLDLOCK) WHERE p.PatientID=:id AND "+SCOPE)
              .param("id",id).param("doctor",doctor).query(Integer.class).list();
    }

    public List<String> codes(String prefix) {
        return db.sql("SELECT PatientCode FROM dbo.Patients WITH(UPDLOCK,HOLDLOCK) WHERE PatientCode LIKE ?")
                                    .param(prefix+"%").query(String.class).list();
    }

    public int insert(Map<String,Object> data, String code) {
        return db.sql("""
                INSERT dbo.Patients(PatientCode,FullName,DOB,Gender,CitizenID,BHYT_Code,Phone,Email,Address,Notes,Occupation,
                                    WorkplaceOrSchool,FamilyMedicalHistory,PersonalMedicalHistory)
                OUTPUT inserted.PatientID VALUES(:code,:FullName,:Dob,:Gender,:CitizenId,:BhytCode,:Phone,:Email,:Address,:Notes,
                                                  :Occupation,:WorkplaceOrSchool,:FamilyMedicalHistory,:PersonalMedicalHistory)
                """).params(data).param("code",code).query(Integer.class).single();
    }

    public void update(int id, Map<String,Object> data) {
        db.sql("""
                UPDATE dbo.Patients SET FullName=:FullName,DOB=:Dob,Gender=:Gender,CitizenID=:CitizenId,BHYT_Code=:BhytCode,
                       Phone=:Phone,Email=:Email,Address=:Address,Notes=:Notes,Occupation=:Occupation,WorkplaceOrSchool=:WorkplaceOrSchool,
                       FamilyMedicalHistory=:FamilyMedicalHistory,PersonalMedicalHistory=:PersonalMedicalHistory WHERE PatientID=:id
                """).params(data).param("id",id).update();
    }

    public void updatePhoto(int id, String photo) {
        db.sql("UPDATE dbo.Patients SET AvatarUrl=:photo WHERE PatientID=:id").param("photo",photo).param("id",id).update();
    }

    public void delete(int id) {
        db.sql("DELETE dbo.Patients WHERE PatientID=?").param(id).update();
    }
}
