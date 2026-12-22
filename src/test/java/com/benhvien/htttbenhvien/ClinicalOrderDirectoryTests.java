package com.benhvien.htttbenhvien;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import java.util.UUID;
import com.benhvien.htttbenhvien.security.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.*;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties={"VNPAY_TMN_CODE=TESTONLY","VNPAY_HASH_SECRET=integration-test-only"})
@AutoConfigureMockMvc
@Transactional
@TestPropertySource("classpath:hospital-test.properties")
class ClinicalOrderDirectoryTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    final String tag="Test-"+UUID.randomUUID();


    @BeforeEach void requireTestDatabase(){
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
    }
    RequestPostProcessor as(Workspace role){
        var principal=new HospitalPrincipal(1,1,null,tag,role);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(principal,null,AuthorityUtils.createAuthorityList("ROLE_"+role.name())));
    }


    int patient,doctor,record,service,peer;
    RequestPostProcessor physician;
    @BeforeEach void setupOrders() {
        requireTestDatabase();
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,tag);
        doctor=db.queryForObject("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",Integer.class,tag,dept);
        peer=db.queryForObject("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",Integer.class,"Khác",dept);
        patient=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",Integer.class,tag);
        record=db.queryForObject("INSERT dbo.MedicalRecords(PatientID,DoctorID,VisitDate) OUTPUT inserted.RecordID VALUES(?,?,GETDATE())",Integer.class,patient,doctor);
        service=db.queryForObject("INSERT dbo.MedicalServices(ServiceName,BasePrice) OUTPUT inserted.ServiceID VALUES(?,100000)",Integer.class,tag);
        var principal=new HospitalPrincipal(1,doctor,null,tag,Workspace.DOCTOR);
        physician=authentication(UsernamePasswordAuthenticationToken.authenticated(principal,null,AuthorityUtils.createAuthorityList("ROLE_DOCTOR")));
    }
    static final String BASE="/Admin/RecordService/";
    MockHttpServletRequestBuilder form(String action,RequestPostProcessor staff){
        return post(BASE+action).with(staff).with(csrf()).param("RecordId",""+record).param("ServiceId",""+service)
            .param("DoctorId",""+doctor).param("ExecuteDate","2021-04-28");
    }
    @Test void deleteUnbilledPendingOrderFromConfirmationForm() throws Exception {
        mvc.perform(form("Create",physician)).andExpect(flash().attributeExists("success"));
        int id=db.queryForObject("SELECT RS_ID FROM dbo.RecordServices WHERE RecordID=?",Integer.class,record);
        var html=mvc.perform(get(BASE+"Delete/"+id).with(physician)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var input=org.jsoup.Jsoup.parse(html).selectFirst("form input[name=RsId]");
        assertThat(input).isNotNull();
        mvc.perform(post(input.closest("form").attr("action")).with(physician).with(csrf()).param("RsId",input.val()))
                .andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.RecordServices WHERE RS_ID=?",Integer.class,id)).isZero();
    }

    @Test void doctorCreatesOrderLabRecordsResultAndWorkingStatusesRemainVisible() throws Exception {
        var lab=as(Workspace.LAB);
        mvc.perform(get(BASE+"Create").with(physician)).andExpect(content().string(containsString(tag)));
        mvc.perform(form("Create",physician)).andExpect(flash().attributeExists("success"));
        int id=db.queryForObject("SELECT RS_ID FROM dbo.RecordServices WHERE RecordID=?",Integer.class,record);
        db.update("UPDATE dbo.RecordServices SET Status='ChoThucHien' WHERE RS_ID=?",id);
        mvc.perform(get(BASE+"Index").with(physician).param("searchString",tag).param("statusFilter","Chờ thực hiện"))
                .andExpect(content().string(containsString(tag))).andExpect(model().attribute("pending",1L));
        mvc.perform(get(BASE+"Edit/"+id).with(lab)).andExpect(content().string(containsString("2021-04-28")));
        mvc.perform(form("Edit/"+id,lab).param("RsId",""+id).param("Status","Đã có kết quả").param("ResultValue","Kết quả mẫu")
                .param("ResultImages","/assets/result.png")).andExpect(flash().attributeExists("success"));
        mvc.perform(get(BASE+"Details/"+id).with(physician)).andExpect(content().string(containsString("Kết quả mẫu")))
               .andExpect(content().string(containsString("/assets/result.png")));
        mvc.perform(get(BASE+"Delete/"+id).with(as(Workspace.ADMIN))).andExpect(content().string(containsString(tag)));
        mvc.perform(get(BASE+"Index").with(as(Workspace.PATIENT))).andExpect(status().isForbidden());
    }
    @Test void doctorScopeAndInvoiceCannotBeBypassedFromTheDirectory() throws Exception {
        int other=db.queryForObject("INSERT dbo.RecordServices(RecordID,ServiceID,DoctorID,Status) OUTPUT inserted.RS_ID VALUES(?,?,?,N'Chờ thực hiện')",Integer.class,record,service,peer);
        mvc.perform(get(BASE+"Details/"+other).with(physician)).andExpect(status().isNotFound());
        mvc.perform(form("Edit/"+other,physician).param("RsId",""+other)).andExpect(status().isNotFound());
        mvc.perform(get(BASE+"Index").with(physician).param("searchString",tag)).andExpect(model().attribute("rows",java.util.List.of()));
        int mine=db.queryForObject("INSERT dbo.RecordServices(RecordID,ServiceID,DoctorID,Status) OUTPUT inserted.RS_ID VALUES(?,?,?,N'Chờ thực hiện')",Integer.class,record,service,doctor);
        int invoice=db.queryForObject("INSERT dbo.Invoices(RecordID,PatientID,Status,TotalAmount) OUTPUT inserted.InvoiceID VALUES(?,?,'ChuaThanhToan',100000)",Integer.class,record,patient);
        db.update("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Dịch vụ',?,?,1,100000)",invoice,service,tag);
        mvc.perform(form("Edit/"+mine,as(Workspace.LAB)).param("RsId",""+mine).param("Status","Đang thực hiện")).andExpect(model().attributeExists("error"));
        mvc.perform(post(BASE+"Delete/"+mine).with(physician).with(csrf()).param("RsId",""+mine)).andExpect(flash().attributeExists("error"));
        assertThat(db.queryForObject("SELECT Status FROM dbo.RecordServices WHERE RS_ID=?",String.class,mine)).isEqualTo("Chờ thực hiện");
        assertThat(db.queryForObject("SELECT CAST(TotalAmount AS int) FROM dbo.Invoices WHERE InvoiceID=?",Integer.class,invoice)).isEqualTo(100000);
    }

    @Test void prescriptionLinesStayTogetherAcrossEditValidationAndDelete() throws Exception {
        String base="/Admin/Prescription/";
        int med=db.queryForObject("INSERT dbo.Medicines(MedicineName,StockQuantity,Price,IsActive) OUTPUT inserted.MedicineID VALUES(?,100,6000,1)",Integer.class,tag);
        mvc.perform(get(base+"Create").with(physician)).andExpect(content().string(containsString(tag)));
        mvc.perform(post(base+"Create").with(physician).with(csrf()).param("RecordId",""+record).param("DoctorId",""+doctor)
                .param("MedicineIds",""+med).param("Quantities","2").param("Dosages","Ghi chú, thử")).andExpect(flash().attributeExists("success"));
        int rx=db.queryForObject("SELECT PrescriptionID FROM dbo.Prescriptions WHERE RecordID=?",Integer.class,record);
        mvc.perform(get(base+"Index").with(physician).param("searchString",tag).param("statusFilter","ChoCapPhat"))
                .andExpect(content().string(containsString(tag))).andExpect(model().attribute("pending",1L));
        mvc.perform(get(base+"Details/"+rx).with(as(Workspace.PHARMACY))).andExpect(content().string(containsString("12.000")))
                .andExpect(content().string(containsString("Ghi chú, thử")));
        mvc.perform(get(base+"Edit/"+rx).with(physician)).andExpect(content().string(containsString("Ghi chú, thử")));
        mvc.perform(post(base+"Edit/"+rx).with(physician).with(csrf()).param("id",""+rx).param("RecordId",""+record)
                .param("DoctorId",""+doctor).param("MedicineIds",""+med,""+med).param("Quantities","3","1").param("Dosages","Thử A","Thử B"))
                .andExpect(model().attributeExists("error")).andExpect(content().string(containsString("Thử B")));
        assertThat(db.queryForObject("SELECT Quantity FROM dbo.PrescriptionDetails WHERE PrescriptionID=?",Integer.class,rx)).isEqualTo(2);
        mvc.perform(post(base+"Edit/"+rx).with(physician).with(csrf()).param("id",""+rx).param("RecordId",""+record)
                .param("DoctorId",""+doctor).param("MedicineIds",""+med).param("Quantities","3").param("Dosages","Thử"))
                .andExpect(redirectedUrl(base+"Details/"+rx));
        mvc.perform(get(base+"Delete/"+rx).with(physician)).andExpect(content().string(containsString(tag)));
        mvc.perform(post(base+"Delete").with(physician).with(csrf()).param("PrescriptionId",""+rx)).andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.PrescriptionDetails WHERE PrescriptionID=?",Integer.class,rx)).isZero();
        mvc.perform(get(base+"Details/"+rx).with(physician)).andExpect(status().isNotFound());
    }

    @Test void prescriptionDirectoryScopesToPrescriberAndProtectsDispensedRows() throws Exception {
        String base="/Admin/Prescription/";
        int rx=db.queryForObject("INSERT dbo.Prescriptions(RecordID,DoctorID,CreateDate,Status) OUTPUT inserted.PrescriptionID VALUES(?,?,GETDATE(),'DaCapPhat')",Integer.class,record,peer);
        mvc.perform(get(base+"Details/"+rx).with(physician)).andExpect(status().isNotFound());
        mvc.perform(get(base+"Index").with(physician).param("searchString",tag)).andExpect(model().attribute("rows",java.util.List.of()));
        mvc.perform(post(base+"Delete").with(as(Workspace.ADMIN)).with(csrf()).param("PrescriptionId",""+rx)).andExpect(flash().attributeExists("error"));
        mvc.perform(get(base+"Index").with(as(Workspace.PATIENT))).andExpect(status().isForbidden());
    }

    @Test void prescriptionPreviewCountsEveryLineButDisplaysOnlyFirstThree() throws Exception {
        int rx = db.queryForObject("""
                INSERT dbo.Prescriptions(RecordID,DoctorID,CreateDate,Status)
                OUTPUT inserted.PrescriptionID VALUES(?,?,GETDATE(),'ChoCapPhat')
                """, Integer.class, record, doctor);
        for (int i = 1; i <= 4; i++) {
            int medicine = db.queryForObject("""
                    INSERT dbo.Medicines(MedicineName,StockQuantity,Price,IsActive)
                    OUTPUT inserted.MedicineID VALUES(?,100,6000,1)
                    """, Integer.class, tag + "-" + i);
            db.update("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity,Dosage) VALUES(?,?,?,?)",
                    rx, medicine, i, "Test");
        }
        var html = mvc.perform(get("/Admin/Prescription/Index").with(physician)
                        .param("searchString", tag).param("statusFilter", "Pending"))
                .andExpect(status().isOk()).andExpect(model().attribute("pending", 1L))
                .andExpect(model().attribute("dispensed", 0L))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(html).contains("/Admin/Prescription/Details/" + rx, "+1 thuốc")
                .containsSubsequence(tag + "-1", tag + "-2", tag + "-3").doesNotContain(tag + "-4");
    }

    @Test void blankPrescriptionRowDoesNotShiftQuantityOrDosageToAnotherMedicine() throws Exception {
        int medicine = db.queryForObject("""
                INSERT dbo.Medicines(MedicineName,StockQuantity,Price,IsActive)
                OUTPUT inserted.MedicineID VALUES(?,100,6000,1)
                """, Integer.class, tag);
        mvc.perform(post("/Admin/Prescription/Create").with(physician).with(csrf())
                        .param("RecordId", "" + record).param("DoctorId", "" + doctor)
                        .param("MedicineIds", "", "" + medicine).param("Quantities", "1", "3")
                        .param("Dosages", "Bỏ qua", "Sau ăn"))
                .andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM dbo.PrescriptionDetails d JOIN dbo.Prescriptions p
                ON p.PrescriptionID=d.PrescriptionID WHERE p.RecordID=? AND p.DoctorID=?
                AND d.MedicineID=? AND d.Quantity=3 AND d.Dosage=N'Sau ăn'
                """, Integer.class, record, doctor, medicine)).isOne();
    }
}
