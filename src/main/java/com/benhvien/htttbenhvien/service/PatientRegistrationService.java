package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.RegistrationRequest;
import com.benhvien.htttbenhvien.validation.InputRules;
import com.benhvien.htttbenhvien.repository.PatientRegistrationRepository.Profile;
import com.benhvien.htttbenhvien.repository.PatientRegistrationRepository;
import com.benhvien.htttbenhvien.security.HospitalAuthenticationProvider;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PatientRegistrationService {
    private final PatientRegistrationRepository patients;
    private final PatientActivationCodes codes;

    PatientRegistrationService(PatientRegistrationRepository patients, PatientActivationCodes codes) {
        this.patients=patients;
        this.codes=codes;
    }

    private Map<String,String> validationErrors(String name, String phone, String password, String confirmation) {
        var errors = new LinkedHashMap<String,String>();
        if (name.isBlank()) errors.put("FullName","Vui lòng nhập họ tên");
        else if (name.length() > 100) errors.put("FullName","Họ tên không được vượt quá 100 ký tự.");
        if (phone.isBlank()) errors.put("PhoneNumber","Vui lòng nhập số điện thoại");
        else if (!InputRules.validPhone(phone)) errors.put("PhoneNumber","Số điện thoại không hợp lệ");
        if (password.isBlank()) errors.put("Password","Vui lòng nhập mật khẩu");
        else if (password.length() < 6 || password.length() > 100) errors.put("Password","Mật khẩu phải có từ 6 đến 100 ký tự");
        if (!password.equals(confirmation)) errors.put("ConfirmPassword","Mật khẩu xác nhận không khớp");
        return errors;
    }

    public static final class ExistingAccount extends IllegalArgumentException {
        ExistingAccount() { super("Hồ sơ hoặc số điện thoại này đã có tài khoản."); }
    }

    public static final class VerificationRequired extends IllegalArgumentException {
        VerificationRequired(String message) { super(message); }
    }

    private static final String REVIEW =
            "Không xác định được hồ sơ phù hợp. Hãy kiểm tra họ tên, số điện thoại hoặc mang giấy tờ tùy thân đến quầy tiếp đón để xác minh.";

    private static String normalizedName(String name) {
        return Normalizer.normalize(name.strip().replaceAll("(?U)\\s+"," "),Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT);
    }

    private static String identity(Profile profile) {
        return String.join("\0", normalizedName(profile.name()), profile.phone(), String.valueOf(profile.dob()), String.valueOf(profile.gender()),
                String.valueOf(profile.citizenId()), String.valueOf(profile.owner()));
    }

    // Compare both common Vietnamese mobile formats, without changing existing login names.
    private static List<String> numbers(String phone) {
        if (phone.matches("0[0-9]{9}")) return List.of(phone,"+84"+phone.substring(1));
        if (phone.matches("[+]84[0-9]{9}")) return List.of(phone,"0"+phone.substring(3));
        return List.of(phone);
    }

    private Profile lookup(String phone) {
        var variants=numbers(phone);
        if (patients.countAccountsByPhone(variants)>0)
            throw new ExistingAccount();
        var matches=patients.lockProfiles(variants);
        if (matches.isEmpty()) return null;
        if (matches.size()!=1) throw new IllegalArgumentException(REVIEW);
        Profile profile=matches.getFirst();
        if (patients.countAccountsByPatient(profile.id())>0)
            throw new ExistingAccount();
        return profile;
    }

    @Transactional
    public String issueCode(int id,HospitalPrincipal user,boolean verified) {
        if (user==null || user.role()!=Workspace.RECEPTION || user.employeeId()==null)
            throw new org.springframework.security.access.AccessDeniedException("Chỉ lễ tân được cấp mã.");
        if (!verified) throw new IllegalArgumentException("Cần đối chiếu giấy tờ tùy thân và số điện thoại trước khi cấp mã.");
        var phone=patients.phone(id).orElseThrow(DoctorVisitService::missing)
                .replaceAll("[ .-]","");
        if (!InputRules.validPhone(phone))
            throw new IllegalArgumentException("Vui lòng kiểm tra số điện thoại trong hồ sơ.");
        var profile=lookup(phone);
        if (profile==null || profile.id()!=id) throw new IllegalArgumentException(REVIEW);
        return codes.issue(id,identity(profile));
    }

    @Transactional
    public void register(RegistrationRequest request) {
        String name = request.name();
        String phone = request.phone();
        String password = request.password();
        String confirmation = request.confirmation();
        String code = request.activationCode();
        var errors=validationErrors(name,phone,password,confirmation);
        LocalDate dob = null;
        try {
            dob = InputRules.birthDate(LocalDate.parse(request.dob()));
            if (dob.getYear() < 1) errors.put("Dob","Vui lòng nhập ngày sinh hợp lệ.");
        } catch (DateTimeParseException ex) {
            errors.put("Dob","Vui lòng nhập ngày sinh hợp lệ.");
        } catch (IllegalArgumentException ex) {
            errors.put("Dob",ex.getMessage());
        }
        if (!"true".equals(request.gender()) && !"false".equals(request.gender()))
            errors.put("Gender","Vui lòng chọn giới tính.");
        if (!errors.isEmpty()) throw new InvalidRegistration(errors);
        boolean gender = Boolean.parseBoolean(request.gender());
        Profile profile=lookup(phone);
        int id;
        if (profile==null) {
            if (code!=null) throw new IllegalArgumentException(REVIEW);
            id=patients.insertPatient(name.strip(), phone, "BN"+UUID.randomUUID().toString().replace("-",""), dob, gender);
        } else {
            if (!normalizedName(profile.name()).equals(normalizedName(name)))
                throw new IllegalArgumentException(REVIEW);
            if (!dob.equals(profile.dob()) || gender != profile.gender()) {
                String message = "Thông tin chưa khớp với hồ sơ. Vui lòng kiểm tra ngày sinh, giới tính hoặc liên hệ quầy tiếp đón.";
                if (code != null) throw new VerificationRequired(message);
                throw new IllegalArgumentException(message);
            }
            if (code==null || code.isBlank()) throw new VerificationRequired(
                    "Bạn đã có hồ sơ. Hãy mang giấy tờ tùy thân đến quầy tiếp đón để nhận mã kích hoạt, sau đó nhập mã bên dưới.");
            if (!codes.consume(profile.id(),identity(profile),code))
                throw new VerificationRequired("Mã không đúng hoặc đã hết hạn. Vui lòng kiểm tra lại hoặc xin mã mới tại quầy tiếp đón.");
            id=profile.id();
            // This link grants access to appointments, history, lab results and edits by a relative.
            if (profile.owner()!=null && patients.detachOwner(id, profile.owner())!=1)
                throw new IllegalArgumentException(REVIEW);
        }
        patients.insertAccount(id, phone, HospitalAuthenticationProvider.encodePatientPassword(password));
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
