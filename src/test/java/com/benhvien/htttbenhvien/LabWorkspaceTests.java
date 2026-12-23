package com.benhvien.htttbenhvien;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import com.benhvien.htttbenhvien.service.ResultImageLinks;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {"VNPAY_TMN_CODE=TESTONLY", "VNPAY_HASH_SECRET=integration-test-only"})
@AutoConfigureMockMvc
@Transactional
@TestPropertySource("classpath:hospital-test.properties")
class LabWorkspaceTests {
    @TempDir
    static Path uploadDir;

    @DynamicPropertySource
    static void uploadProps(DynamicPropertyRegistry registry) {
        registry.add("hospital.lab-upload-dir", () -> uploadDir.toAbsolutePath().toString());
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired jakarta.persistence.EntityManager em;

    String marker = "XN-" + UUID.randomUUID().toString().substring(0, 8);
    int dept, doctor, patient, service, labEmp;
    RequestPostProcessor lab, physician;

    int number(String sql, Object... args) {
        return db.queryForObject(sql, Integer.class, args);
    }

    RequestPostProcessor staff(int empId, Workspace role) {
        var principal = new HospitalPrincipal(empId, empId, null, marker, role);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, AuthorityUtils.createAuthorityList("ROLE_" + role.name())));
    }

    @BeforeEach
    void setup() {
        assertThat(db.queryForObject("SELECT DB_NAME()", String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        dept = number("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)", marker);
        doctor = number("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')", marker, dept);
        labEmp = number("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Kỹ thuật viên')", marker, dept);
        patient = number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19920304',1)", marker);
        service = number("INSERT dbo.MedicalServices(ServiceName,BasePrice) OUTPUT inserted.ServiceID VALUES(?,120000)", marker);
        physician = staff(doctor, Workspace.DOCTOR);
        lab = staff(labEmp, Workspace.LAB);
    }

    @Test
    void enforcesPaymentPreconditionThenAllowsResultUploadUpdateAndPrint() throws Exception {
        int record = number("INSERT dbo.MedicalRecords(PatientID,DoctorID,VisitDate,RecordType) OUTPUT inserted.RecordID VALUES(?,?,GETDATE(),N'Khám ngoại trú')", patient, doctor);
        int rsId = number("INSERT dbo.RecordServices(RecordID,DoctorID,ServiceID,ExecuteDate,Status,ResultValue) OUTPUT inserted.RS_ID VALUES(?,?,?,GETDATE(),N'Chờ thực hiện',?)",
                record, doctor, service, "Chỉ định kiểm tra mẫu");
        int invoice = number("INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,BhytAmount,DiscountAmount,PatientAmount,Status) OUTPUT inserted.InvoiceID VALUES(?,?,120000,0,0,120000,'ChuaThanhToan')", patient, record);
        db.update("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Dịch vụ',?,?,1,120000)", invoice, service, marker);

        mvc.perform(post("/Admin/LabWorkspace/AcceptRequest").with(lab).with(csrf()).param("rsId", "" + rsId))
                .andExpect(flash().attribute("error", containsString("chưa được thanh toán")));
        assertThat(db.queryForObject("SELECT Status FROM dbo.RecordServices WHERE RS_ID=?", String.class, rsId)).isEqualTo("Chờ thực hiện");

        db.update("UPDATE dbo.Invoices SET Status='DaThanhToan' WHERE InvoiceID=?", invoice);
        mvc.perform(post("/Admin/LabWorkspace/AcceptRequest").with(lab).with(csrf()).param("rsId", "" + rsId))
                .andExpect(flash().attributeExists("success"));

        var invalidFile = new MockMultipartFile("imageFiles", "bad.png", "image/png", "not-an-image".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/Admin/LabWorkspace/SubmitResult").file(invalidFile).with(lab).with(csrf())
                .param("rsId", "" + rsId).param("resultValue", "Kết quả hợp lệ"))
                .andExpect(flash().attribute("error", containsString("không phải hình ảnh")));

        var img = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        var out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        var validFile = new MockMultipartFile("imageFiles", "scan.png", "image/png", out.toByteArray());

        mvc.perform(multipart("/Admin/LabWorkspace/SubmitResult").file(validFile).with(lab).with(csrf())
                .param("rsId", "" + rsId)
                .param("resultValue", "Chỉ số trong giới hạn bình thường")
                .param("resultImages", "/assets/pacs-sample.jpg"))
                .andExpect(flash().attributeExists("success"));

        String storedImages = db.queryForObject("SELECT ResultImages FROM dbo.RecordServices WHERE RS_ID=?", String.class, rsId);
        var parsedLinks = ResultImageLinks.read(storedImages);
        assertThat(parsedLinks).hasSize(2);
        String uploadedUrl = parsedLinks.stream().filter(u -> u.startsWith("/lab-results/")).findFirst().orElseThrow();

        mvc.perform(get(uploadedUrl).with(physician)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get(uploadedUrl).with(staff(99, Workspace.PHARMACY))).andExpect(status().isForbidden());
        mvc.perform(get("/lab-results/missing-file.png").with(lab)).andExpect(status().isNotFound());

        String indexHtml = mvc.perform(get("/Admin/LabWorkspace/Index").with(lab)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        var indexDoc = Jsoup.parse(indexHtml);
        assertThat(indexDoc.select("a[href='" + uploadedUrl + "']")).isNotEmpty();

        String printHtml = mvc.perform(get("/Admin/LabWorkspace/PrintResult/" + rsId).with(lab)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        var printDoc = Jsoup.parse(printHtml);
        assertThat(printDoc.select("a[href='" + uploadedUrl + "'] img[src='" + uploadedUrl + "']")).hasSize(1);
        assertThat(printDoc.text()).doesNotContain(uploadedUrl);
        assertThat(printDoc.text()).contains("Chỉ số trong giới hạn bình thường");

        mvc.perform(multipart("/Admin/LabWorkspace/UpdateResult").with(lab).with(csrf())
                .param("rsId", "" + rsId)
                .param("resultValue", "Kết quả sau đối chiếu bổ sung")
                .param("resultImages", uploadedUrl))
                .andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT ResultValue FROM dbo.RecordServices WHERE RS_ID=?", String.class, rsId))
                .isEqualTo("Kết quả sau đối chiếu bổ sung");

        mvc.perform(post("/Admin/LabWorkspace/SubmitResult").with(lab).with(csrf())
                .param("rsId", "" + rsId).param("resultValue", "Ghi đè"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    void recordServiceEditPreselectsIdsAndAllowsMultipartImageUpload() throws Exception {
        int record = number("INSERT dbo.MedicalRecords(PatientID,DoctorID,VisitDate) OUTPUT inserted.RecordID VALUES(?,?,GETDATE())", patient, doctor);
        int rsId = number("INSERT dbo.RecordServices(RecordID,DoctorID,ServiceID,ExecuteDate,Status) OUTPUT inserted.RS_ID VALUES(?,?,?,GETDATE(),N'Đang thực hiện')",
                record, doctor, service);

        String editHtml = mvc.perform(get("/Admin/RecordService/Edit/" + rsId).with(lab))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        var editDoc = Jsoup.parse(editHtml);
        assertThat(editDoc.selectFirst("#RecordId option[selected]").val()).isEqualTo("" + record);
        assertThat(editDoc.selectFirst("#ServiceId option[selected]").val()).isEqualTo("" + service);
        assertThat(editDoc.selectFirst("#DoctorId option[selected]").val()).isEqualTo("" + doctor);

        var img = new BufferedImage(3, 3, BufferedImage.TYPE_INT_RGB);
        var out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        var file = new MockMultipartFile("imageFiles", "ultrasound.png", "image/png", out.toByteArray());

        mvc.perform(multipart("/Admin/RecordService/Edit/" + rsId).file(file).with(lab).with(csrf())
                .param("RsId", "" + rsId)
                .param("RecordId", "" + record)
                .param("ServiceId", "" + service)
                .param("DoctorId", "" + doctor)
                .param("Status", "Đã có kết quả")
                .param("ResultValue", "Hình ảnh siêu âm rõ"))
                .andExpect(flash().attributeExists("success"));

        String stored = db.queryForObject("SELECT ResultImages FROM dbo.RecordServices WHERE RS_ID=?", String.class, rsId);
        assertThat(stored).startsWith("/lab-results/");

        String detailsHtml = mvc.perform(get("/Admin/RecordService/Details/" + rsId).with(lab))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        var detailsDoc = Jsoup.parse(detailsHtml);
        assertThat(detailsDoc.select("img[src='" + stored + "']")).hasSize(1);
    }

    private RequestPostProcessor patientSession(int id) {
        var principal = new HospitalPrincipal(id, null, id, marker, Workspace.PATIENT);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, AuthorityUtils.createAuthorityList("ROLE_PATIENT")));
    }

    private int request(int record, int orderingDoctor) {
        return number("""
                INSERT dbo.RecordServices(RecordID,DoctorID,ServiceID,ExecuteDate,Status)
                OUTPUT inserted.RS_ID VALUES(?,?,?,GETDATE(),'DangThucHien')
                """, record, orderingDoctor, service);
    }

    private String upload(int id) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(6, 5, BufferedImage.TYPE_INT_RGB), "png", out);
        var file = new MockMultipartFile("imageFiles", "scan.png", "image/png", out.toByteArray());
        mvc.perform(multipart("/Admin/LabWorkspace/SubmitResult").file(file).with(lab).with(csrf())
                .param("rsId", "" + id).param("resultValue", marker)).andExpect(flash().attributeExists("success"));
        return db.queryForObject("SELECT ResultImages FROM dbo.RecordServices WHERE RS_ID=?", String.class, id);
    }

    @Test void limitsImagesToTheRecordAndClinicalRoles() throws Exception {
        int ordering = number("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')", marker, dept);
        int record = number("INSERT dbo.MedicalRecords(PatientID,DoctorID,IsEmergency) OUTPUT inserted.RecordID VALUES(?,?,0)", patient,doctor);
        int id = request(record, ordering);
        String url = upload(id);
        for (var who : java.util.List.of(lab, physician, staff(ordering,Workspace.DOCTOR),
                staff(labEmp,Workspace.ADMIN), patientSession(patient))) {
            mvc.perform(get(url).with(who)).andExpect(status().isOk())
                    .andExpect(content().contentType("image/png")).andExpect(header().string("Cache-Control",containsString("no-store")));
        }
        mvc.perform(get(url)).andExpect(status().is3xxRedirection());
        for (var role : java.util.List.of(Workspace.CASHIER,Workspace.ACCOUNTING,Workspace.PHARMACY,
                Workspace.RECEPTION,Workspace.NURSE)) {
            mvc.perform(get(url).with(staff(labEmp,role))).andExpect(status().isForbidden());
        }
        mvc.perform(get(url).with(staff(labEmp,Workspace.DOCTOR))).andExpect(status().isNotFound());
        var emergency = staff(labEmp,Workspace.EMERGENCY);
        mvc.perform(get(url).with(emergency)).andExpect(status().isNotFound());
        db.update("UPDATE dbo.MedicalRecords SET IsEmergency=1 WHERE RecordID=?",record);
        mvc.perform(get(url).with(emergency)).andExpect(status().isOk());
        db.update("UPDATE dbo.RecordServices SET ResultImages=? WHERE RS_ID=?",url+".bak",id);
        mvc.perform(get(url).with(lab)).andExpect(status().isNotFound());
        db.update("UPDATE dbo.RecordServices SET ResultImages=NULL WHERE RS_ID=?",id);
        mvc.perform(get(url).with(patientSession(patient))).andExpect(status().isNotFound());
    }

    @Test void respectsFamilyMembershipAndPublicationOnBothProfileAndImage() throws Exception {
        int owner = number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800304',1)", marker);
        int record = number("INSERT dbo.MedicalRecords(PatientID,DoctorID,VisitDate) OUTPUT inserted.RecordID VALUES(?,?,GETDATE())",patient,doctor);
        int id = request(record, doctor);
        String url = upload(id);
        var session = patientSession(owner);
        String details = "/Profile/RecordDetails/" + record;
        mvc.perform(get(url).with(session)).andExpect(status().isNotFound());
        mvc.perform(get(details).with(session)).andExpect(status().isForbidden());
        db.update("UPDATE dbo.Patients SET CreatedByPatientId=? WHERE PatientID=?",owner,patient);
        em.clear(); // Reload JPA entities after changing family membership via JDBC.
        mvc.perform(get(url).with(session)).andExpect(status().isOk());
        mvc.perform(get(details).with(session)).andExpect(status().isOk()).andExpect(content().string(containsString(url)));
        db.update("UPDATE dbo.RecordServices SET Status='DangThucHien' WHERE RS_ID=?",id);
        em.clear();
        mvc.perform(get(url).with(session)).andExpect(status().isNotFound());
        mvc.perform(get(url).with(patientSession(patient))).andExpect(status().isNotFound());
        mvc.perform(get(details).with(session)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString(url))));
        mvc.perform(get(url).with(lab)).andExpect(status().isOk());
    }

    @Test void activationRevokesSavedImageUrlForThePreviousDelegate() throws Exception {
        int owner=number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800304',1)",marker);
        String phone="09"+String.format("%08d",Integer.toUnsignedLong(marker.hashCode())%100000000);
        db.update("UPDATE dbo.Patients SET Phone=?,CreatedByPatientId=? WHERE PatientID=?",phone,owner,patient);
        int record=number("INSERT dbo.MedicalRecords(PatientID,DoctorID,VisitDate) OUTPUT inserted.RecordID VALUES(?,?,GETDATE())",patient,doctor);
        String url=upload(request(record,doctor));
        var former=patientSession(owner);
        mvc.perform(get(url).with(former)).andExpect(status().isOk());
        var receipt=mvc.perform(post("/Admin/Patient/ActivationCode/"+patient).with(staff(doctor,Workspace.RECEPTION))
                .with(csrf()).param("verified","true")).andExpect(model().attributeExists("activationCode")).andReturn();
        String code=(String)receipt.getModelAndView().getModel().get("activationCode");
        mvc.perform(post("/Account/Register").with(csrf()).param("FullName",marker).param("PhoneNumber",phone)
                .param("Dob","1992-03-04").param("Gender","true")
                .param("Password",marker).param("ConfirmPassword",marker).param("ActivationCode",code))
                .andExpect(redirectedUrl("/Account/Login"));
        mvc.perform(get(url).with(former)).andExpect(status().isNotFound());
        mvc.perform(get(url).with(patientSession(patient))).andExpect(status().isOk());
    }

    @Test void privateLinksCannotBeReassignedThroughEitherEditor() throws Exception {
        int record = number("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)",patient,doctor);
        int another = number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19940506',1)",marker);
        int otherRecord = number("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)",another,doctor);
        int first = request(record, doctor);
        String url = upload(first);
        int second = request(otherRecord, doctor);
        mvc.perform(post("/Admin/LabWorkspace/SubmitResult").with(lab).with(csrf())
                .param("rsId",""+second).param("resultValue",marker).param("resultImages",url))
                .andExpect(flash().attributeExists("error"));
        for (int key : new int[]{first, second}) {
            mvc.perform(post("/Admin/RecordService/Edit/"+key).with(physician).with(csrf())
                    .param("RsId",""+key).param("RecordId",""+otherRecord).param("ServiceId",""+service)
                    .param("DoctorId",""+doctor).param("Status","Đã có kết quả").param("ResultImages",url))
                    .andExpect(model().attributeExists("error"));
        }
        mvc.perform(get(url).with(patientSession(another))).andExpect(status().isNotFound());
        mvc.perform(get(url).with(patientSession(patient))).andExpect(status().isOk());
    }
}
