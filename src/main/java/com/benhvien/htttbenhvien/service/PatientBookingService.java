package com.benhvien.htttbenhvien.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PatientBookingService {
    private static final List<String> SLOTS = List.of("07:00","08:00","09:00","10:00","11:00","13:00","14:00","15:00","16:00");
    private final JdbcClient db;
    public PatientBookingService(JdbcClient db) { this.db = db; }

    @Transactional
    public void book(int owner, Map<String,String> form) {
        LocalDate day = LocalDate.parse(form.getOrDefault("AppDate",""));
        String slot = form.get("TimeSlot");
        if (slot == null || !SLOTS.contains(slot) || !day.atTime(LocalTime.parse(slot)).isAfter(LocalDateTime.now()))
            throw new IllegalArgumentException("Vui lòng chọn khung giờ khám còn hiệu lực.");
        int doctor = Integer.parseInt(form.getOrDefault("DoctorId","0"));
        var valid = db.sql("SELECT EmpID FROM dbo.Employees WITH (UPDLOCK,HOLDLOCK) WHERE EmpID=:id AND JobTitle LIKE N'%Bác sĩ%'")
                .param("id",doctor).query(Integer.class).optional();
        if (valid.isEmpty()) throw new IllegalArgumentException("Vui lòng chọn bác sĩ.");
        int taken = db.sql("""
                SELECT COUNT(*) FROM dbo.Appointments WITH (UPDLOCK,HOLDLOCK)
                WHERE DoctorID=:doctor AND AppDate>=:day AND AppDate<DATEADD(day,1,:day) AND TimeSlot=:slot
                AND (Status IS NULL OR Status NOT IN (:cancelled))
                """).param("doctor",doctor).param("day",day).param("slot",slot)
                .param("cancelled",AppointmentService.CANCELLED).query(Integer.class).single();
        if (taken>=15) throw new IllegalArgumentException("Khung giờ đã đủ 15 người, vui lòng chọn giờ khác.");
        String postedSchedule=form.getOrDefault("ScheduleId","").strip();
        Integer schedule=null;
        if (!postedSchedule.isEmpty()) {
            schedule=db.sql("SELECT ScheduleID FROM dbo.DoctorSchedules WITH(HOLDLOCK) WHERE ScheduleID=TRY_CONVERT(int,?) AND DoctorID=? AND WorkDate=? AND IsAvailable=1")
                       .param(postedSchedule).param(doctor).param(day).query(Integer.class).optional()
                       .orElseThrow(()->new IllegalArgumentException("Ca trực đã thay đổi, vui lòng chọn lại."));
        }
        int patient = switch (form.getOrDefault("BookingType","self")) {
            case "self" -> {
                updateOwnProfile(owner, form);
                yield owner;
            }
            case "relative" -> relative(owner,form);
            default -> throw new IllegalArgumentException("Loại đặt lịch không hợp lệ.");
        };
        db.sql("""
                INSERT dbo.Appointments(PatientID,DoctorID,AppDate,TimeSlot,Reason,Status,CreatedDate,ScheduleID)
                VALUES(:patient,:doctor,:day,:slot,:reason,'ChoXacNhan',GETDATE(),:schedule)
                """).param("patient",patient).param("doctor",doctor).param("day",day)
                .param("slot",slot).param("reason",form.get("Reason")).param("schedule",schedule).update();
    }

    private void updateOwnProfile(int owner, Map<String,String> form) {
        var params = patientDetails(form);
        if (params.values().stream().allMatch(java.util.Objects::isNull)) return;
        // Chỉ cập nhật hồ sơ trong phiên đăng nhập. Ô bỏ trống giữ giá trị đã lưu.
        params.put("owner", owner);
        db.sql("""
                UPDATE dbo.Patients SET Email=COALESCE(:Email,Email), DOB=COALESCE(:dob,DOB),
                    Gender=COALESCE(:gender,Gender), Address=COALESCE(:Address,Address),
                    CitizenID=COALESCE(:CitizenId,CitizenID), BHYT_Code=COALESCE(:BhytCode,BHYT_Code),
                    Occupation=COALESCE(:Occupation,Occupation), WorkplaceOrSchool=COALESCE(:WorkplaceOrSchool,WorkplaceOrSchool)
                WHERE PatientID=:owner
                """).params(params).update();
    }

    private static String field(Map<String,String> form, String key, int limit) {
        String value = form.getOrDefault("Patient." + key, "").strip();
        if (value.length() > limit) throw new IllegalArgumentException("Thông tin bệnh nhân vượt quá độ dài cho phép.");
        return value.isEmpty() ? null : value;
    }

    private static Map<String,Object> patientDetails(Map<String,String> form) {
        var params = new java.util.HashMap<String,Object>();
        params.put("CitizenId", field(form, "CitizenId", 20));
        params.put("BhytCode", field(form, "BhytCode", 20));
        params.put("Address", field(form, "Address", 255));
        params.put("Occupation", field(form, "Occupation", 200));
        params.put("WorkplaceOrSchool", field(form, "WorkplaceOrSchool", 500));
        String email = field(form, "Email", 100);
        if (email != null && !email.matches("[^@\\s]+@[^@\\s]+"))
            throw new IllegalArgumentException("Vui lòng nhập email hợp lệ.");
        params.put("Email", email);
        String dob = form.getOrDefault("Patient.Dob", "").strip();
        try {
            LocalDate date = dob.isEmpty() ? null : LocalDate.parse(dob);
            if (date != null && date.isAfter(LocalDate.now()))
                throw new IllegalArgumentException("Ngày sinh không được sau ngày hiện tại.");
            params.put("dob", date);
        } catch (java.time.format.DateTimeParseException ex) {
            throw new IllegalArgumentException("Vui lòng nhập ngày sinh hợp lệ.");
        }
        String gender = form.get("Patient.Gender");
        if (gender != null && !"true".equals(gender) && !"false".equals(gender))
            throw new IllegalArgumentException("Vui lòng chọn giới tính.");
        params.put("gender", gender == null ? null : Boolean.valueOf(gender));
        return params;
    }

    private int relative(int owner,Map<String,String> form) {
        var params = patientDetails(form);
        params.put("FullName", field(form, "FullName", 100));
        params.put("Phone", field(form, "Phone", 15));
        if (params.get("FullName")==null || params.get("Phone")==null)
            throw new IllegalArgumentException("Vui lòng nhập họ tên và số điện thoại người thân.");
        params.put("owner",owner);
        params.putIfAbsent("gender", false);
        String selected=form.getOrDefault("SelectedRelativeId","");
        if (!selected.isBlank()) {
            int id=db.sql("SELECT PatientID FROM dbo.Patients WITH (UPDLOCK,HOLDLOCK) WHERE PatientID=:id AND CreatedByPatientId=:owner")
                    .param("id",Integer.parseInt(selected)).param("owner",owner).query(Integer.class).optional()
                    .orElseThrow(()->new IllegalArgumentException("Hồ sơ người thân không thuộc tài khoản này."));
            params.put("id",id);
            db.sql("""
                    UPDATE dbo.Patients SET FullName=:FullName,Phone=:Phone,Email=COALESCE(:Email,Email),
                    DOB=COALESCE(:dob,DOB),Gender=:gender,Address=COALESCE(:Address,Address),CitizenID=COALESCE(:CitizenId,CitizenID),
                    BHYT_Code=COALESCE(:BhytCode,BHYT_Code),Occupation=COALESCE(:Occupation,Occupation),
                    WorkplaceOrSchool=COALESCE(:WorkplaceOrSchool,WorkplaceOrSchool) WHERE PatientID=:id AND CreatedByPatientId=:owner
                    """).params(params).update();
            return id;
        }
        if (params.get("dob")==null) throw new IllegalArgumentException("Vui lòng nhập ngày sinh của người thân.");
        // Số liên hệ có thể dùng chung. Không tự chọn hồ sơ để ghi đè khi thêm người thân.
        boolean duplicate = db.sql("""
                SELECT TOP (1) PatientID FROM dbo.Patients WITH (UPDLOCK,HOLDLOCK)
                WHERE CreatedByPatientId=:owner AND
                    (CitizenID=:CitizenId OR BHYT_Code=:BhytCode OR
                     (FullName=:FullName AND DOB=:dob AND Phone=:Phone))
                """).params(params).query(Integer.class).optional().isPresent();
        if (duplicate) throw new IllegalArgumentException("Thông tin trùng hồ sơ đã lưu. Vui lòng chọn đúng người thân trong danh sách.");
        params.put("code","BN"+UUID.randomUUID().toString().replace("-",""));
        return db.sql("""
                INSERT dbo.Patients(FullName,Phone,Email,DOB,Gender,Address,CitizenID,BHYT_Code,Occupation,WorkplaceOrSchool,CreatedByPatientId,PatientCode)
                OUTPUT inserted.PatientID VALUES(:FullName,:Phone,:Email,:dob,:gender,:Address,:CitizenId,:BhytCode,:Occupation,:WorkplaceOrSchool,:owner,:code)
                """).params(params).query(Integer.class).single();
    }
}
