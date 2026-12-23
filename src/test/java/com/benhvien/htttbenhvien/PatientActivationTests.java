package com.benhvien.htttbenhvien;

import com.benhvien.htttbenhvien.security.*;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.*;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource("classpath:hospital-test.properties")
class PatientActivationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired jakarta.persistence.EntityManager em;
    private static final String REGISTER="/Account/Register", ISSUE="/Admin/Patient/ActivationCode/";
    private final String name="Nguyễn An "+UUID.randomUUID().toString().substring(0,8);
    private final String phone="09"+String.format("%08d",Integer.toUnsignedLong(name.hashCode())%100000000);
    private final String password="Mật khẩu dài "+ "ư".repeat(50);
    private int owner,patient;

    private int number(String query,Object... args) {
        return db.queryForObject(query,Integer.class,args);
    }
    private RequestPostProcessor as(Workspace role) {
        boolean member=role==Workspace.PATIENT;
        var user=new HospitalPrincipal(1,member?null:1,member?owner:null,"Thử",role);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(user,null,AuthorityUtils.createAuthorityList("ROLE_"+role)));
    }
    @BeforeEach void prepare() {
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        owner=number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(N'Người đặt hộ','19800101',1)");
        patient=number("INSERT dbo.Patients(FullName,Phone,DOB,Gender,CreatedByPatientId) OUTPUT inserted.PatientID VALUES(?,?,'20010101',0,?)",name,phone,owner);
    }
    private MockHttpServletRequestBuilder registrationForm(String label,String tel) {
        return post(REGISTER).with(csrf()).param("FullName",label).param("PhoneNumber",tel)
                .param("Password",password).param("ConfirmPassword",password);
    }
    private MockHttpServletRequestBuilder register(String label,String tel) {
        return registrationForm(label,tel).param("Dob","2001-01-01").param("Gender","false");
    }

    @Test void newAccountsPersistBirthDateAndGender() throws Exception {
        mvc.perform(get(REGISTER)).andExpect(content().string(containsString("max=\""+LocalDate.now()+"\"")))
                .andExpect(content().string(containsString("name=\"Gender\"")));
        for (boolean male : new boolean[]{true,false}) {
            String tel=(male?"07":"08")+phone.substring(2);
            mvc.perform(registrationForm(name,tel).param("Dob","1996-02-29").param("Gender",Boolean.toString(male)))
                    .andExpect(redirectedUrl("/Account/Login"));
            assertThat(number("""
                    SELECT COUNT(*) FROM dbo.Patients p JOIN dbo.PatientAccounts a ON a.PatientId=p.PatientID
                    WHERE a.PhoneNumber=? AND p.DOB='19960229' AND p.Gender=?
                    """,tel,male)).isOne();
        }
    }

    @Test void registrationRejectsMissingInvalidAndFutureDemographics() throws Exception {
        String tel="08"+phone.substring(2);
        mvc.perform(registrationForm(name,tel)).andExpect(model().attributeExists("fieldErrors"))
                .andExpect(content().string(containsString("Vui lòng chọn giới tính")))
                .andExpect(content().string(containsString("Vui lòng nhập ngày sinh")));
        for (String bad : new String[]{"1995-02-29",LocalDate.now().plusDays(1).toString()})
            mvc.perform(registrationForm(name,tel).param("Dob",bad).param("Gender","false"))
                    .andExpect(model().attribute("gender","false")).andExpect(model().attributeExists("fieldErrors"));
        mvc.perform(registrationForm(name,tel).param("Dob","1996-02-29").param("Gender","unknown"))
                .andExpect(model().attribute("dob","1996-02-29"))
                .andExpect(content().string(containsString("Vui lòng chọn giới tính")));
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE Phone=?",tel)).isZero();
        assertThat(number("SELECT COUNT(*) FROM dbo.PatientAccounts WHERE PhoneNumber=?",tel)).isZero();
    }

    @Test void activationCannotOverwriteAnExistingDateOrGender() throws Exception {
        String code=issue();
        for (String[] values : new String[][]{{"2001-01-02","false"},{"2001-01-01","true"}})
            mvc.perform(registrationForm(name,phone).param("Dob",values[0]).param("Gender",values[1])
                    .param("ActivationCode",code)).andExpect(model().attributeExists("formError"));
        unchanged();
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND DOB='20010101' AND Gender=0",patient)).isOne();
        mvc.perform(register(name,phone).param("ActivationCode",code)).andExpect(redirectedUrl("/Account/Login"));
    }
    private String issue() throws Exception {
        var result=mvc.perform(post(ISSUE+patient).with(as(Workspace.RECEPTION)).with(csrf()).param("verified","true"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("activationCode")).andReturn();
        String code=(String)result.getModelAndView().getModel().get("activationCode");
        assertThat(code).matches("[A-F0-9]{12}");
        assertThat(result.getResponse().getContentAsString()).contains(code);
        return code;
    }
    private void unchanged() {
        assertThat(number("SELECT COUNT(*) FROM dbo.PatientAccounts WHERE PatientId=?",patient)).isZero();
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND CreatedByPatientId=?",patient,owner)).isOne();
    }

    @Test void onlyReceptionAfterVerificationCanIssue() throws Exception {
        mvc.perform(get("/Admin/Patient/Details/"+patient).with(as(Workspace.RECEPTION)))
                .andExpect(content().string(containsString(ISSUE+patient)));
        mvc.perform(get("/Admin/Patient/Details/"+patient).with(as(Workspace.ADMIN)))
                .andExpect(content().string(not(containsString(ISSUE))));
        for (var role : new Workspace[]{Workspace.PATIENT,Workspace.ADMIN,Workspace.DOCTOR,Workspace.CASHIER})
            mvc.perform(post(ISSUE+patient).with(as(role)).with(csrf()).param("verified","true"))
                    .andExpect(status().isForbidden());
        mvc.perform(post(ISSUE+patient).with(as(Workspace.RECEPTION)).param("verified","true"))
                .andExpect(status().isForbidden());
        mvc.perform(post(ISSUE+patient).with(as(Workspace.RECEPTION)).with(csrf()))
                .andExpect(model().attributeExists("activationError")).andExpect(model().attributeDoesNotExist("activationCode"));
        unchanged();
    }

    @Test void invalidNameWrongCodeReissueAndChangedProfileFailClosed() throws Exception {
        mvc.perform(get(REGISTER)).andExpect(content().string(not(containsString("name=\"ActivationCode\""))));
        mvc.perform(register("Người khác",phone)).andExpect(model().attribute("needsCode",false))
                .andExpect(content().string(not(containsString(name))));
        mvc.perform(register(name,"+84"+phone.substring(1))).andExpect(model().attribute("needsCode",true))
                .andExpect(content().string(containsString("name=\"ActivationCode\"")))
                .andExpect(content().string(not(containsString(password))));
        String old=issue(), current=issue();
        mvc.perform(register(name,phone).param("ActivationCode",old)).andExpect(model().attribute("needsCode",true))
                .andExpect(content().string(not(containsString(old))));
        mvc.perform(register(name,"08"+phone.substring(2)).param("ActivationCode",current))
                .andExpect(model().attributeExists("formError"));
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE Phone=?","08"+phone.substring(2))).isZero();
        db.update("UPDATE dbo.Patients SET DOB='20020202' WHERE PatientID=?",patient);
        mvc.perform(register(name,phone).param("ActivationCode",current)).andExpect(model().attribute("needsCode",true));
        unchanged();
    }

    @Test void activateExistingStandaloneProfileDirectly() throws Exception {
        db.update("UPDATE dbo.Patients SET CreatedByPatientId=NULL WHERE PatientID=?",patient);
        mvc.perform(get(REGISTER).param("activate","true")).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"ActivationCode\"")));
        mvc.perform(register(name,phone).param("ActivationCode",issue()))
                .andExpect(redirectedUrl("/Account/Login"));
        assertThat(number("SELECT COUNT(*) FROM dbo.PatientAccounts WHERE PatientId=? AND PhoneNumber=?",patient,phone)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE Phone=?",phone)).isOne();
        mvc.perform(post(ISSUE+patient).with(as(Workspace.RECEPTION)).with(csrf()).param("verified","true"))
                .andExpect(model().attributeExists("activationError")).andExpect(model().attributeDoesNotExist("activationCode"));
    }

    @Test void duplicateProfilesAreNotAutomaticallyMerged() throws Exception {
        db.update("INSERT dbo.Patients(FullName,Phone,DOB,Gender) VALUES(?,?,'19990101',1)",name,phone);
        mvc.perform(register(name,phone)).andExpect(model().attribute("needsCode",false)).andExpect(model().attributeExists("formError"));
        mvc.perform(post(ISSUE+patient).with(as(Workspace.RECEPTION)).with(csrf()).param("verified","true"))
                .andExpect(model().attributeExists("activationError")).andExpect(model().attributeDoesNotExist("activationCode"));
        unchanged();
    }

    @Test void accountOnAnotherPhoneCannotBeReplacedEvenWhenInactive() throws Exception {
        db.update("INSERT dbo.PatientAccounts(PhoneNumber,Password,PatientId,IsActive) VALUES(?,?,?,0)","07"+phone.substring(2),"locked",patient);
        mvc.perform(register(name,phone)).andExpect(model().attribute("existingAccount",true))
                .andExpect(content().string(containsString("/Contact/Index")));
        assertThat(number("SELECT COUNT(*) FROM dbo.PatientAccounts WHERE PatientId=? AND IsActive=0",patient)).isOne();
        assertThat(number("SELECT CreatedByPatientId FROM dbo.Patients WHERE PatientID=?",patient)).isEqualTo(owner);
    }

    @Test void activationKeepsClinicalHistoryAndRevokesFormerDelegate() throws Exception {
        int dept=number("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",name);
        int doctor=number("INSERT dbo.Employees(FullName,JobTitle,DeptID) OUTPUT inserted.EmpID VALUES(?,N'Bác sĩ',?)",name,dept);
        int visit=number("INSERT dbo.MedicalRecords(PatientID,DoctorID,Conclusion) OUTPUT inserted.RecordID VALUES(?,?,N'Kết luận thử')",patient,doctor);
        db.update("INSERT dbo.Prescriptions(RecordID,DoctorID,Note,Status) VALUES(?,?,N'Ghi chú thử','Dispensed')",visit,doctor);
        db.update("INSERT dbo.Invoices(PatientID,RecordID,Status,TotalAmount,PatientAmount) VALUES(?,?,'Paid',100000,100000)",patient,visit);
        db.update("INSERT dbo.Appointments(DoctorID,PatientID,AppDate,Status) VALUES(?,?,DATEADD(day,2,GETDATE()),'Pending')",doctor,patient);
        String detail="/Profile/RecordDetails/"+visit;
        mvc.perform(get(detail).with(as(Workspace.PATIENT))).andExpect(status().isOk());
        String code=issue();
        unchanged();
        mvc.perform(register(name.toUpperCase(java.util.Locale.ROOT).replace(" ","  "),phone).param("ActivationCode",code))
                .andExpect(redirectedUrl("/Account/Login")).andExpect(flash().attribute("registered",true));
        em.clear();
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE Phone=?",phone)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND CreatedByPatientId IS NULL AND FullName=? AND DOB='20010101'",patient,name)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.PatientAccounts WHERE PatientId=? AND PhoneNumber=? AND IsActive=1 AND Password<>?",patient,phone,password)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.Invoices WHERE PatientID=? AND RecordID=? AND PatientAmount=100000",patient,visit)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.Appointments WHERE PatientID=?",patient)).isOne();
        mvc.perform(register(name,phone).param("ActivationCode",code)).andExpect(model().attribute("existingAccount",true));
        var login=mvc.perform(post("/Account/Login").with(csrf()).param("PhoneNumber",phone)
                .param("Password",password).param("returnUrl","/Profile/Index"))
                .andExpect(redirectedUrl("/Profile/Index")).andReturn();
        var session=(MockHttpSession)login.getRequest().getSession(false);
        mvc.perform(get(detail).session(session)).andExpect(status().isOk()).andExpect(content().string(containsString("Ghi chú thử")));
        mvc.perform(get(detail).with(as(Workspace.PATIENT))).andExpect(status().isForbidden());
        mvc.perform(get("/Profile/MedicalHistory").param("patientId",""+patient).with(as(Workspace.PATIENT)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/Booking/Index").with(as(Workspace.PATIENT)).with(csrf())
                .param("BookingType","relative").param("SelectedRelativeId",""+patient).param("DoctorId",""+doctor)
                .param("AppDate",LocalDate.now().plusDays(1).toString()).param("TimeSlot","08:00")
                .param("Patient.FullName","Không được sửa").param("Patient.Phone",phone))
                .andExpect(model().attribute("formError","Hồ sơ người thân không thuộc tài khoản này."));
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND FullName=?",patient,name)).isOne();
    }

    private int doctorForBooking() {
        int dept = number("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)", name);
        return number("INSERT dbo.Employees(FullName,JobTitle,DeptID) OUTPUT inserted.EmpID VALUES(?,N'Bác sĩ',?)", name, dept);
    }

    @Test void activationAlsoRevokesNotificationAndAvatarAccess() throws Exception {
        int doctor = doctorForBooking();
        db.update("""
                INSERT dbo.Appointments(DoctorID,PatientID,AppDate,TimeSlot,Status)
                VALUES(?,?,DATEADD(day,2,GETDATE()),'08:00','Confirmed')
                """, doctor, patient);
        String path = "/Profile/GetNotifications";
        mvc.perform(get(path).with(as(Workspace.PATIENT))).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].patientId").value(patient))
                .andExpect(jsonPath("$.data[0].patientName").value(name))
                .andExpect(jsonPath("$.data[0].time").value("08:00"))
                .andExpect(jsonPath("$.data[0].phone").doesNotExist());
        mvc.perform(register(name,phone).param("ActivationCode",issue()))
                .andExpect(redirectedUrl("/Account/Login"));
        em.clear();
        mvc.perform(get(path).with(as(Workspace.PATIENT))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get("/Profile/Avatar/" + patient).with(as(Workspace.PATIENT)))
                .andExpect(status().isForbidden());
        assertThat(number("SELECT COUNT(*) FROM dbo.Appointments WHERE PatientID=?",patient)).isOne();
    }

    @Test void fullSlotDoesNotWriteProfileAndCancellationFreesOnePlace() throws Exception {
        int doctor = doctorForBooking();
        LocalDate day = LocalDate.now().plusDays(3);
        db.update("UPDATE dbo.Patients SET Address=N'Địa chỉ cũ' WHERE PatientID=?",owner);
        for (int i = 0; i < 15; i++) {
            int other = number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19980101',0)",
                    name + i);
            db.update("""
                    INSERT dbo.Appointments(DoctorID,PatientID,AppDate,TimeSlot,Status)
                    VALUES(?,?,?,'08:00','Confirmed')
                    """, doctor, other, day);
        }
        var booking = post("/Booking/Index").with(as(Workspace.PATIENT)).with(csrf())
                .param("DoctorId", "" + doctor).param("AppDate", day.toString()).param("TimeSlot", "08:00")
                .param("Patient.Address", "Địa chỉ mới").param("BookingType","self")
                .param("SelectedRelativeId","" + patient).param("Patient.PatientID","" + patient);
        mvc.perform(booking).andExpect(status().isOk())
                .andExpect(model().attribute("formError", "Khung giờ đã đủ 15 người, vui lòng chọn giờ khác."));
        assertThat(number("SELECT COUNT(*) FROM dbo.Appointments WHERE PatientID=?",owner)).isZero();
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND Address=N'Địa chỉ cũ'",owner)).isOne();
        db.update("UPDATE TOP (1) dbo.Appointments SET Status='Cancelled' WHERE DoctorID=?",doctor);
        mvc.perform(booking).andExpect(redirectedUrl("/Booking/Index"));
        assertThat(number("SELECT COUNT(*) FROM dbo.Appointments WHERE PatientID=? AND DoctorID=?",owner,doctor)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND Address=N'Địa chỉ mới'",owner)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND Address IS NULL",patient)).isOne();
    }

    @Test void profileEditDistinguishesOmittedFieldsFromClearedFields() throws Exception {
        db.update("""
                UPDATE dbo.Patients SET Email='old@example.org', Occupation=N'Giáo viên', CitizenID=?, BHYT_Code=?
                WHERE PatientID=?
                """, phone, "BH" + phone, owner);
        mvc.perform(post("/Profile/Edit").with(as(Workspace.PATIENT)).with(csrf())
                .param("PatientID","" + patient).param("FullName","Người đặt hộ").param("Dob","1980-01-01")
                .param("Gender","true").param("Email","").param("CitizenId","").param("BhytCode",""))
                .andExpect(redirectedUrl("/Profile/Index"));
        em.flush();
        em.clear();
        assertThat(number("""
                SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND Email IS NULL AND Occupation=N'Giáo viên'
                AND CitizenID=? AND BHYT_Code=?
                """, owner, phone, "BH" + phone)).isOne();
        unchanged();
    }
}
