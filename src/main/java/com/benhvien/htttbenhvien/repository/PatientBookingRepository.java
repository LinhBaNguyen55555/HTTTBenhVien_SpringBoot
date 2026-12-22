package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.request.BookingDetails;
import com.benhvien.htttbenhvien.dto.response.BookingPage;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PatientBookingRepository {
    private final JdbcClient db;

    private static final String PATIENT = "SELECT PatientID,FullName,Phone,Email,CONVERT(char(10),DOB,23) AS DOB,Gender,CitizenID,BHYT_Code,Address,Occupation,WorkplaceOrSchool FROM dbo.Patients ";

    public BookingPage.Patient patient(int id) {
        return db.sql(PATIENT+"WHERE PatientID=:id").param("id",id).query(BookingPage.Patient.class).single();
    }

    public List<BookingPage.Patient> relatives(int id) {
        return db.sql(PATIENT+"WHERE CreatedByPatientId=:id ORDER BY FullName")
                .param("id",id).query(BookingPage.Patient.class).list();
    }

    public List<BookingPage.Doctor> doctors() {
        return db.sql("SELECT EmpID,DeptID,FullName,Specialty FROM dbo.Employees WHERE JobTitle LIKE N'%Bác sĩ%' ORDER BY FullName")
                .query(BookingPage.Doctor.class).list();
    }

    public List<BookingPage.Department> departments() {
        return db.sql("""
                SELECT d.DeptID,d.DeptName FROM dbo.Departments d JOIN dbo.DeptTypes t ON t.DeptTypeID=d.DeptTypeID
                WHERE t.DeptTypeName=N'Lâm sàng' ORDER BY d.DeptName
                """).query(BookingPage.Department.class).list();
    }

    public Optional<Integer> lockDoctor(int doctor) {
        return db.sql("SELECT EmpID FROM dbo.Employees WITH (UPDLOCK,HOLDLOCK) WHERE EmpID=:id AND JobTitle LIKE N'%Bác sĩ%'")
                .param("id",doctor).query(Integer.class).optional();
    }

    public int countSlot(int doctor, LocalDate day, String slot, Set<String> cancelled) {
        return db.sql("""
                SELECT COUNT(*) FROM dbo.Appointments WITH (UPDLOCK,HOLDLOCK)
                WHERE DoctorID=:doctor AND AppDate>=:day AND AppDate<DATEADD(day,1,:day) AND TimeSlot=:slot
                AND (Status IS NULL OR Status NOT IN (:cancelled))
                """).param("doctor",doctor).param("day",day).param("slot",slot)
                .param("cancelled",cancelled).query(Integer.class).single();
    }

    public Optional<Integer> availableSchedule(String postedSchedule, int doctor, LocalDate day) {
        return db.sql("SELECT ScheduleID FROM dbo.DoctorSchedules WITH(HOLDLOCK) WHERE ScheduleID=TRY_CONVERT(int,?) AND DoctorID=? AND WorkDate=? AND IsAvailable=1")
                       .param(postedSchedule).param(doctor).param(day).query(Integer.class).optional();
    }

    public void insert(int patient, int doctor, LocalDate day, String slot, String reason, Integer schedule) {
        db.sql("""
                INSERT dbo.Appointments(PatientID,DoctorID,AppDate,TimeSlot,Reason,Status,CreatedDate,ScheduleID)
                VALUES(:patient,:doctor,:day,:slot,:reason,'ChoXacNhan',GETDATE(),:schedule)
                """).param("patient",patient).param("doctor",doctor).param("day",day)
                .param("slot",slot).param("reason",reason).param("schedule",schedule).update();
    }

    private Map<String,Object> fields(int owner, BookingDetails details) {
        var params = new HashMap<String,Object>();
        params.put("owner", owner);
        params.put("CitizenId", details.citizenId());
        params.put("BhytCode", details.bhytCode());
        params.put("Address", details.address());
        params.put("Occupation", details.occupation());
        params.put("WorkplaceOrSchool", details.workplaceOrSchool());
        params.put("Email", details.email());
        params.put("dob", details.dob());
        params.put("gender", details.gender());
        return params;
    }

    public void updateOwner(int owner, BookingDetails details) {
        var params = fields(owner, details);
        db.sql("""
                UPDATE dbo.Patients SET Email=COALESCE(:Email,Email), DOB=COALESCE(:dob,DOB),
                    Gender=COALESCE(:gender,Gender), Address=COALESCE(:Address,Address),
                    CitizenID=COALESCE(:CitizenId,CitizenID), BHYT_Code=COALESCE(:BhytCode,BHYT_Code),
                    Occupation=COALESCE(:Occupation,Occupation), WorkplaceOrSchool=COALESCE(:WorkplaceOrSchool,WorkplaceOrSchool)
                WHERE PatientID=:owner
                """).params(params).update();
    }

    public Optional<Integer> lockRelative(int owner, int id) {
        return db.sql("SELECT PatientID FROM dbo.Patients WITH (UPDLOCK,HOLDLOCK) WHERE PatientID=:id AND CreatedByPatientId=:owner")
                    .param("id",id).param("owner",owner).query(Integer.class).optional();
    }

    private Map<String,Object> relativeFields(int owner, String name, String phone, BookingDetails details) {
        var params = fields(owner, details);
        params.put("FullName", name);
        params.put("Phone", phone);
        params.putIfAbsent("gender", false);
        return params;
    }

    public void updateRelative(int owner, int id, String name, String phone, BookingDetails details) {
        var params = relativeFields(owner, name, phone, details);
        params.put("id", id);
        db.sql("""
                    UPDATE dbo.Patients SET FullName=:FullName,Phone=:Phone,Email=COALESCE(:Email,Email),
                    DOB=COALESCE(:dob,DOB),Gender=:gender,Address=COALESCE(:Address,Address),CitizenID=COALESCE(:CitizenId,CitizenID),
                    BHYT_Code=COALESCE(:BhytCode,BHYT_Code),Occupation=COALESCE(:Occupation,Occupation),
                    WorkplaceOrSchool=COALESCE(:WorkplaceOrSchool,WorkplaceOrSchool) WHERE PatientID=:id AND CreatedByPatientId=:owner
                    """).params(params).update();
    }

    public boolean duplicateRelative(int owner, String name, String phone, BookingDetails details) {
        var params = relativeFields(owner, name, phone, details);
        return db.sql("""
                SELECT TOP (1) PatientID FROM dbo.Patients WITH (UPDLOCK,HOLDLOCK)
                WHERE CreatedByPatientId=:owner AND
                    (CitizenID=:CitizenId OR BHYT_Code=:BhytCode OR
                     (FullName=:FullName AND DOB=:dob AND Phone=:Phone))
                """).params(params).query(Integer.class).optional().isPresent();
    }

    public int insertRelative(int owner, String name, String phone, BookingDetails details, String code) {
        var params = relativeFields(owner, name, phone, details);
        params.put("code", code);
        return db.sql("""
                INSERT dbo.Patients(FullName,Phone,Email,DOB,Gender,Address,CitizenID,BHYT_Code,Occupation,WorkplaceOrSchool,CreatedByPatientId,PatientCode)
                OUTPUT inserted.PatientID VALUES(:FullName,:Phone,:Email,:dob,:gender,:Address,:CitizenId,:BhytCode,:Occupation,:WorkplaceOrSchool,:owner,:code)
                """).params(params).query(Integer.class).single();
    }
}
