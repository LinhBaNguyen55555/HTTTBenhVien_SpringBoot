package com.benhvien.htttbenhvien.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.UUID;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PatientRegistrationService {
    private final JdbcClient db;
    public PatientRegistrationService(JdbcClient db) { this.db=db; }

    private Map<String,String> validationErrors(String name, String phone, String password, String confirmation) {
        var errors = new LinkedHashMap<String,String>();
        if (name.isBlank()) errors.put("FullName","Vui lòng nhập họ tên");
        else if (name.length() > 100) errors.put("FullName","Họ tên không được vượt quá 100 ký tự.");
        if (phone.isBlank()) errors.put("PhoneNumber","Vui lòng nhập số điện thoại");
        else if (phone.length() > 15 || !phone.matches("[+]?[0-9]{8,15}")) errors.put("PhoneNumber","Số điện thoại không hợp lệ");
        if (password.isBlank()) errors.put("Password","Vui lòng nhập mật khẩu");
        else if (password.length() < 6 || password.length() > 100) errors.put("Password","Mật khẩu phải có từ 6 đến 100 ký tự");
        if (!password.equals(confirmation)) errors.put("ConfirmPassword","Mật khẩu xác nhận không khớp");
        return errors;
    }

    @Transactional
    public void register(String name,String phone,String password,String confirmation) {
        var errors = validationErrors(name,phone,password,confirmation);
        if (!errors.isEmpty()) throw new InvalidRegistration(errors);
        if (db.sql("SELECT COUNT(*) FROM dbo.PatientAccounts WITH (UPDLOCK,HOLDLOCK) WHERE PhoneNumber=:phone")
                .param("phone",phone).query(Integer.class).single()>0)
            throw new IllegalArgumentException("Số điện thoại này đã được đăng ký tài khoản.");
        if (db.sql("SELECT COUNT(*) FROM dbo.Patients WITH (UPDLOCK,HOLDLOCK) WHERE Phone=:phone")
                .param("phone",phone).query(Integer.class).single()>0)
            throw new IllegalArgumentException("Số điện thoại đã gắn với hồ sơ. Vui lòng liên hệ lễ tân để xác minh.");
        int id=db.sql("""
                INSERT dbo.Patients(FullName,Phone,PatientCode,DOB,Gender) OUTPUT inserted.PatientID
                VALUES(:name,:phone,:code,'20000101',0)
                """).param("name",name.strip()).param("phone",phone).param("code","BN"+UUID.randomUUID().toString().replace("-","")).query(Integer.class).single();
        String hash;
        try { hash=Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(password.getBytes(StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
        db.sql("INSERT dbo.PatientAccounts(PhoneNumber,Password,PatientId,CreatedDate,IsActive) VALUES(:phone,:hash,:id,GETDATE(),1)")
                .param("phone",phone).param("hash",hash).param("id",id).update();
    }

    public static final class InvalidRegistration extends IllegalArgumentException {
        private final Map<String,String> fields;
        InvalidRegistration(Map<String,String> fields) {
            super("Vui lòng kiểm tra lại thông tin nhập vào.");
            this.fields = Map.copyOf(fields);
        }
        public Map<String,String> fields() { return fields; }
    }
}
