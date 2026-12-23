package com.benhvien.htttbenhvien.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PatientRegistrationRepository {
    private final JdbcClient db;

    public record Profile(int id, String name, String phone, LocalDate dob, boolean gender, String citizenId, Integer owner) {
        @Override public String toString() { return "Profile[redacted]"; }
    }

    public int countAccountsByPhone(List<String> variants) {
        return db.sql("SELECT COUNT(*) FROM dbo.PatientAccounts WITH (UPDLOCK,HOLDLOCK) WHERE PhoneNumber IN (:phones)")
                .param("phones",variants).query(Integer.class).single();
    }

    public List<Profile> lockProfiles(List<String> variants) {
        return db.sql("""
                SELECT TOP (2) PatientID,FullName,Phone,DOB,Gender,CitizenID,CreatedByPatientId
                FROM dbo.Patients WITH (UPDLOCK,HOLDLOCK)
                WHERE REPLACE(REPLACE(REPLACE(Phone,' ',''),'-',''),'.','') IN (:phones)
                """).param("phones",variants).query((rs,n)->new Profile(rs.getInt("PatientID"),
                    rs.getString("FullName"),rs.getString("Phone"),rs.getObject("DOB",LocalDate.class),rs.getBoolean("Gender"),
                    rs.getString("CitizenID"),rs.getObject("CreatedByPatientId",Integer.class))).list();
    }

    public int countAccountsByPatient(int id) {
        return db.sql("SELECT COUNT(*) FROM dbo.PatientAccounts WITH (UPDLOCK,HOLDLOCK) WHERE PatientId=?")
                .param(id).query(Integer.class).single();
    }

    public Optional<String> phone(int id) {
        return db.sql("SELECT COALESCE(Phone,'') FROM dbo.Patients WHERE PatientID=?")
                .param(id).query(String.class).optional();
    }

    public int insertPatient(String name, String phone, String code, LocalDate dob, boolean gender) {
        return db.sql("""
                    INSERT dbo.Patients(FullName,Phone,PatientCode,DOB,Gender) OUTPUT inserted.PatientID
                    VALUES(:name,:phone,:code,:dob,:gender)
                    """).param("name",name).param("phone",phone).param("code",code)
                    .param("dob",dob).param("gender",gender)
                    .query(Integer.class).single();
    }

    public int detachOwner(int id, int owner) {
        return db.sql("UPDATE dbo.Patients SET CreatedByPatientId=NULL WHERE PatientID=? AND CreatedByPatientId=?")
                    .param(id).param(owner).update();
    }

    public void insertAccount(int id, String phone, String hash) {
        db.sql("INSERT dbo.PatientAccounts(PhoneNumber,Password,PatientId,CreatedDate,IsActive) VALUES(:phone,:hash,:id,GETDATE(),1)")
                .param("phone",phone).param("hash",hash).param("id",id).update();
    }
}
