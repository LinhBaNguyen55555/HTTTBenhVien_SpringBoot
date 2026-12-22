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
class EmergencyWorkspaceTests {
    private static final String BASE="/Admin/EmergencyWorkspace/";
    @org.junit.jupiter.api.io.TempDir static java.nio.file.Path uploadDir;
    @org.springframework.test.context.DynamicPropertySource
    static void uploadProps(org.springframework.test.context.DynamicPropertyRegistry registry) {
        registry.add("hospital.lab-upload-dir", () -> uploadDir.toAbsolutePath().toString());
    }
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    int doctor,dept,id,patient;
    RequestPostProcessor staff;
    String marker="Kiểm thử "+UUID.randomUUID().toString().substring(0,8);

    int number(String sql,Object... args){return db.queryForObject(sql,Integer.class,args);}
    int amount(){
        return number("SELECT CONVERT(int,PatientAmount) FROM dbo.Invoices WHERE RecordID=?",id);
    }
    MockHttpServletRequestBuilder submit(String action){
        return post(BASE+action).with(staff).with(csrf()).param("RecordId",""+id).param("recordId",""+id);
    }
    @BeforeEach void start() throws Exception {
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        dept=number("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",marker);
        doctor=number("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",marker,dept);
        var principal=new HospitalPrincipal(1,doctor,null,marker,Workspace.EMERGENCY);
        staff=authentication(UsernamePasswordAuthenticationToken.authenticated(principal,null,AuthorityUtils.createAuthorityList("ROLE_EMERGENCY")));
        mvc.perform(submit("Triage").param("IsAnonymous","true").param("TriageLevel","2")
             .param("TriageNotes",marker).param("PulseRate","91")).andExpect(flash().attributeExists("success"));
        id=number("SELECT RecordID FROM dbo.MedicalRecords WHERE DoctorID=? AND IsEmergency=1",doctor);
        patient=number("SELECT PatientID FROM dbo.MedicalRecords WHERE RecordID=?",id);
        assertThat(amount()).isEqualTo(150000);
    }

    @Test void adminOnlyObservesAllSixWorkspaces() throws Exception {
        var admin=authentication(UsernamePasswordAuthenticationToken.authenticated(
                new HospitalPrincipal(2,doctor,null,"Quản trị",Workspace.ADMIN),null,
                AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
        int app=number("""
                INSERT dbo.Appointments(PatientID,DoctorID,AppDate,TimeSlot,Status)
                OUTPUT inserted.AppID VALUES(?,?,DATEADD(day,-1,GETDATE()),'08:00-08:30','Confirmed')
                """,patient,doctor);
        for (String desk : new String[]{"Doctor","Reception","Emergency","Lab","Cashier","Pharmacy"}) {
            String base = "/Admin/"+desk+"Workspace";
            var response=mvc.perform(get(base+"/Index").with(admin)).andExpect(status().isOk())
                    .andExpect(model().attribute("workspaceReadOnly",true)).andReturn().getResponse();
            var page=org.jsoup.Jsoup.parse(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
            var main=page.selectFirst("main");
            assertThat(main.text()).contains("Chỉ xem");
            assertThat(main.select("form, a[href*=Workspace], [data-toggle=modal], [type=submit]")).isEmpty();
            if (desk.equals("Emergency")) {
                assertThat(main.select("#record-card-"+id)).hasSize(1);
                assertThat(main.select(".er-filters button")).hasSize(6);
                assertThat(page.html()).doesNotContain("triageRegisterModal","openQuickTriageModal");
            }
            if (desk.equals("Doctor")) assertThat(main.text()).contains("Mã BN: "+patient);
            assertThat(db.queryForObject("SELECT Status FROM dbo.Appointments WHERE AppID=?",String.class,app))
                    .isEqualTo("Confirmed");
            mvc.perform(get(base).with(admin)).andExpect(status().isOk());
        }
        for (String path : new String[]{"ReceptionWorkspace/AutoConfirmAll","EmergencyWorkspace/Triage",
                "EmergencyWorkspace/Discharge","DoctorWorkspace/CancelAppointment","LabWorkspace/SubmitResult",
                "CashierWorkspace/ProcessPayment","PharmacyWorkspace/DispensePrescription"}) {
            mvc.perform(post("/Admin/"+path).with(admin).with(csrf())).andExpect(status().isForbidden());
        }
        for (String path : new String[]{"DoctorWorkspace/Examine","EmergencyWorkspace/Examine",
                "LabWorkspace/PrintResult/1","CashierWorkspace/PrintInvoice/1","PharmacyWorkspace/PrintPrescription/1",
                "DoctorWorkspace/GenerateVnpayQrCode","CashierWorkspace/PaymentCallbackVnpay"}) {
            mvc.perform(get("/Admin/"+path).with(admin)).andExpect(status().isForbidden());
        }
    }

    @Test void phoneSearchDistinguishesSharedNumberWithoutDisclosingEitherName() throws Exception {
        String url="/Admin/Patient/SearchByPhone";
        String phone="09"+java.util.concurrent.ThreadLocalRandom.current().nextInt(10000000,99999999);
        mvc.perform(get(url).with(staff).param("phone","   ")).andExpect(jsonPath("$.success").value(false));
        mvc.perform(get(url).with(staff).param("phone",phone)).andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.ambiguous").doesNotExist());
        int original=number("INSERT dbo.Patients(FullName,DOB,Phone,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',?,1)",marker,phone);
        mvc.perform(get(url).with(user("lab").roles("LAB")).param("phone",phone)).andExpect(status().isForbidden());
        mvc.perform(get(url).with(staff).param("phone"," "+phone+" ")).andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.fullName").value(marker));
        mvc.perform(submit("Triage").param("TriageLevel","2").param("Phone",phone).param("FullName",marker))
                .andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE PatientID=? AND IsEmergency=1",original)).isOne();
        db.update("INSERT dbo.Patients(FullName,DOB,Phone,Gender) VALUES(?,'19900101',?,1)",marker+" B",phone);
        mvc.perform(get(url).with(staff).param("phone",phone)).andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.ambiguous").value(true)).andExpect(jsonPath("$.fullName").doesNotExist());
        mvc.perform(submit("Triage").param("TriageLevel","2").param("Phone",phone).param("FullName",marker))
                .andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM dbo.MedicalRecords r JOIN dbo.Patients p ON r.PatientID=p.PatientID WHERE p.Phone=?",phone)).isOne();
    }

    @Test void existingIdentityIsCheckedBeforeSavingAddressAndNeverReplacesDobWithAge() throws Exception {
        String phone="09"+java.util.concurrent.ThreadLocalRandom.current().nextInt(10000000,99999999);
        int original=number("INSERT dbo.Patients(FullName,DOB,Phone,Gender,Address) OUTPUT inserted.PatientID VALUES(?,'19800523',?,1,N'Vinh')",marker,phone);
        mvc.perform(get("/Admin/Patient/SearchByPhone").with(staff).param("phone",phone))
             .andExpect(jsonPath("$.patientId").value(original));
        var failure=mvc.perform(submit("Triage").param("TriageLevel","3").param("FullName",marker).param("Phone",phone)
                .param("MatchedPatientId",""+patient).param("Address","Địa chỉ nhập lại").param("TriageNotes","Dữ liệu thử")
                .param("PulseRate","85").param("Ignore","private-test-value"))
             .andExpect(flash().attributeExists("error","intakeDraft")).andReturn();
        mvc.perform(get(BASE+"Index").with(staff).flashAttrs(failure.getFlashMap()))
             .andExpect(content().string(containsString("Địa chỉ nhập lại")))
             .andExpect(content().string(org.hamcrest.Matchers.not(containsString("private-test-value"))));
        mvc.perform(submit("Triage").param("TriageLevel","3").param("FullName","Khác").param("Phone",phone))
             .andExpect(flash().attributeExists("error"));
        mvc.perform(submit("Triage").param("TriageLevel","3").param("FullName",marker).param("Phone",phone)
                .param("MatchedPatientId",""+original).param("OriginalAddress","Đã cũ").param("Address","Mới"))
             .andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE PatientID=?",original)).isZero();
        mvc.perform(submit("Triage").param("TriageLevel","3").param("FullName",marker).param("Phone",phone)
                .param("MatchedPatientId",""+original).param("OriginalAddress","Vinh").param("Address","Địa chỉ mới")
                .param("Gender","true").param("Age",""+(java.time.LocalDate.now().getYear()-1980)))
             .andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND DOB='19800523' AND Address=N'Địa chỉ mới'",original)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE PatientID=?",original)).isOne();
    }

    @Test void anonymousTriageIgnoresPreviouslyVisibleContactData() throws Exception {
        mvc.perform(submit("Triage").param("IsAnonymous","true").param("TriageLevel","3")
                .param("FullName",marker).param("Phone","0900000000").param("Address","old address"))
                .andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE FullName=? AND Phone IS NULL AND Address=N'Không rõ'",marker)).isOne();
    }

    @Test void identifyingEmergencyPatientRejectsFutureBirthDate() throws Exception {
        String name = marker + " draft";
        mvc.perform(submit("UpdatePatientInfo").param("patientId",""+patient).param("fullName",name)
                .param("dob",java.time.LocalDate.now().plusDays(1).toString()).param("gender","true"))
                .andExpect(flash().attribute("error",containsString("Ngày sinh")));
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND FullName=?",patient,name)).isZero();
        assertThat(amount()).isEqualTo(150000);
    }

    @Test void triageVerifyIdentityAndSeparateVitalObservationsFromNotes() throws Exception {
        mvc.perform(get(BASE+"Index").with(staff)).andExpect(status().isOk())
                .andExpect(content().string(containsString("triageRegisterModal")))
                .andExpect(content().string(containsString("cardActions-"+id)))
                .andExpect(content().string(containsString("record-card-"+id)));
        mvc.perform(submit("UpdateTriage").param("triageLevel","1").param("notes","Đổi mức")).andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT TriageLevel FROM dbo.MedicalRecords WHERE RecordID=?",id)).isOne();
        mvc.perform(submit("UpdatePatientInfo").param("patientId",""+patient).param("fullName",marker)
          .param("dob","1980-05-12").param("gender","true")).andExpect(flash().attributeExists("success"));
        mvc.perform(submit("SaveRecord").param("section","vitals").param("PulseRate","87").param("SpO2","97")).andExpect(flash().attributeExists("success"));
        mvc.perform(submit("SaveRecord").param("section","clinical").param("PulseRate","91").param("Symptoms",marker)).andExpect(flash().attributeExists("success"));
        mvc.perform(get(BASE+"GetVitalSignsHistory").with(staff).param("recordId",""+id))
           .andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[1].pulseRate").value("87"));
        assertThat(number("SELECT PulseRate FROM dbo.MedicalRecords WHERE RecordID=?",id)).isEqualTo(87);
        mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+id)).andExpect(status().isOk()).andExpect(content().string(containsString(marker)));
    }

    @Test void fullVitalHistoryDoesNotOverwriteEarlierMeasurements() throws Exception {
        int capacity=number("SELECT COL_LENGTH('dbo.MedicalRecords','VitalSigns')/2");
        if(capacity<=0) return; // An unlimited column has no short-history boundary.
        String entry="120/80|91|36,7|98|2026-03-12T08:30:00";
        int count=(capacity+1)/(entry.length()+1);
        String history=String.join(";",java.util.Collections.nCopies(count,entry));
        db.update("UPDATE dbo.MedicalRecords SET VitalSigns=? WHERE RecordID=?",history,id);
        mvc.perform(submit("SaveRecord").param("section","vitals").param("PulseRate","99")
                .param("Temperature","37,1").param("BloodPressure","121/80").param("SpO2","98"))
                .andExpect(flash().attribute("error",containsString("Chưa lưu lần đo mới")));
        assertThat(db.queryForObject("SELECT VitalSigns FROM dbo.MedicalRecords WHERE RecordID=?",String.class,id))
                .isEqualTo(history);
        assertThat(number("SELECT PulseRate FROM dbo.MedicalRecords WHERE RecordID=?",id)).isEqualTo(91);
        mvc.perform(get(BASE+"GetVitalSignsHistory").with(staff).param("recordId",""+id))
                .andExpect(jsonPath("$.length()").value(count));
    }

    @Test void preservesLegacyVitalHistoryWhenAddingANewObservation() throws Exception {
        String prior = "120/80|72|36,7|98|2026-03-12T08:30:00";
        db.update("UPDATE dbo.MedicalRecords SET VitalSigns=? WHERE RecordID=?",prior,id);
        mvc.perform(submit("SaveRecord").param("section","vitals").param("Temperature","37,2"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(get(BASE+"GetVitalSignsHistory").with(staff).param("recordId",""+id))
                .andExpect(jsonPath("$[0].time").value("2026-03-12T08:30:00"))
                .andExpect(jsonPath("$[0].temperature").value("36,7"))
                .andExpect(jsonPath("$[1].temperature").value("37.2"));
        assertThat(db.queryForObject("SELECT VitalSigns FROM dbo.MedicalRecords WHERE RecordID=?",String.class,id))
                .startsWith(prior+";");
    }

    @Test void servicesPrescriptionsAndDischargeHandOffCorrectBalance() throws Exception {
        int service=number("INSERT dbo.MedicalServices(ServiceName,BasePrice) OUTPUT inserted.ServiceID VALUES(?,100000)",marker);
        int medicine=number("INSERT dbo.Medicines(MedicineName,StockQuantity,Price,IsActive) OUTPUT inserted.MedicineID VALUES(?,100,1000,1)",marker);
        mvc.perform(submit("AddEmergencyService").param("ServiceId",""+service)).andExpect(flash().attributeExists("success"));
        mvc.perform(submit("AddPrescription").param("MedicineIds",""+medicine).param("Quantities","2").param("Dosages","Ghi chú, mẫu"))
           .andExpect(flash().attributeExists("success"));
        assertThat(amount()).isEqualTo(252000);
        int rx=number("SELECT PrescriptionID FROM dbo.Prescriptions WHERE RecordID=?",id);
        mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+id)).andExpect(status().isOk())
           .andExpect(content().string(containsString("Ghi chú, mẫu"))).andExpect(content().string(containsString("data-details=")));
        mvc.perform(get("/Admin/PharmacyWorkspace/PrintPrescription/"+rx).with(staff)).andExpect(status().isOk());
        mvc.perform(submit("EditPrescription").param("PrescriptionId",""+rx).param("MedicineIds",""+medicine)
           .param("Quantities","3").param("Dosages","Mẫu")).andExpect(flash().attributeExists("success"));
        assertThat(amount()).isEqualTo(253000);
        mvc.perform(submit("DeletePrescription").param("id",""+rx)).andExpect(flash().attributeExists("success"));
        assertThat(amount()).isEqualTo(250000);
        mvc.perform(submit("Discharge").param("conclusion",marker)).andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT Status FROM dbo.Invoices WHERE RecordID=?",String.class,id)).isEqualTo("ChuaThanhToan");
        mvc.perform(submit("AddEmergencyService").param("ServiceId",""+service)).andExpect(flash().attributeExists("error"));
        assertThat(amount()).isEqualTo(250000);
    }

    private RequestPostProcessor employee(Workspace workspace) {
        int employee=number("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,?)",marker,dept,workspace.getLabel());
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                new HospitalPrincipal(employee,employee,null,marker,workspace),null,
                AuthorityUtils.createAuthorityList("ROLE_"+workspace.name())));
    }

    @Test void emergencyLabBeforePaymentThenDepartmentHandoffAndSettlement() throws Exception {
        int service=number("INSERT dbo.MedicalServices(ServiceName,BasePrice) OUTPUT inserted.ServiceID VALUES(?,100000)",marker);
        int invoice=number("SELECT InvoiceID FROM dbo.Invoices WHERE RecordID=?",id);
        var lab=employee(Workspace.LAB);
        var cashier=employee(Workspace.CASHIER);
        String result="Kết quả thử "+marker;
        mvc.perform(submit("AddEmergencyService").param("ServiceId",""+service))
                .andExpect(flash().attributeExists("success"));
        int order=number("SELECT RS_ID FROM dbo.RecordServices WHERE RecordID=? AND ServiceID=?",id,service);
        mvc.perform(post("/Admin/LabWorkspace/AcceptRequest").with(lab).with(csrf()).param("rsId",""+order))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(post("/Admin/LabWorkspace/SubmitResult").with(lab).with(csrf()).param("rsId",""+order)
                .param("resultValue",result)).andExpect(flash().attributeExists("success"));
        mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+id))
                .andExpect(status().isOk()).andExpect(content().string(containsString(result)));
        assertThat(number("SELECT COUNT(*) FROM dbo.Invoices WHERE InvoiceID=? AND Status='CapCuu_ChuaThanhToan' AND PatientAmount=250000",invoice)).isOne();
        mvc.perform(submit("Transfer").param("transferType","ChuyenKhoa").param("targetDeptId",""+dept)
                .param("transferReason",marker)).andExpect(flash().attributeExists("success"));
        mvc.perform(submit("Discharge").param("conclusion","Gửi trùng")).andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE RecordID=? AND TargetDeptId=? AND RecordType=N'Nhập viện'",id,dept)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.Invoices WHERE InvoiceID=? AND Status='ChuaThanhToan'",invoice)).isOne();
        for(String outcome:new String[]{"success","error"})
            mvc.perform(post("/Admin/CashierWorkspace/ProcessPayment").with(cashier).with(csrf())
                    .param("invoiceId",""+invoice).param("paymentMethod","Tiền mặt")).andExpect(flash().attributeExists(outcome));
        assertThat(number("SELECT COUNT(*) FROM dbo.Invoices WHERE RecordID=? AND Status='DaThanhToan' AND PatientAmount=250000",id)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.InvoiceDetails WHERE InvoiceID=?",invoice)).isEqualTo(2);
        mvc.perform(get(BASE+"Index").with(staff)).andExpect(content().string(org.hamcrest.Matchers.not(containsString("record-card-"+id+"\""))));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"ChuyenKhoa","ChuyenVien","Discharge"})
    void paidEmergencyCanFinishExactlyOnceWithoutBillingAgain(String route) throws Exception {
        int invoice=number("SELECT InvoiceID FROM dbo.Invoices WHERE RecordID=?",id);
        mvc.perform(post("/Admin/CashierWorkspace/ProcessPayment").with(employee(Workspace.CASHIER)).with(csrf())
                .param("invoiceId",""+invoice).param("paymentMethod","Tiền mặt")).andExpect(flash().attributeExists("success"));
        var original=db.queryForMap("SELECT * FROM dbo.Invoices WHERE InvoiceID=?",invoice);
        var lines=db.queryForList("SELECT * FROM dbo.InvoiceDetails WHERE InvoiceID=?",invoice);
        String board=mvc.perform(get(BASE+"Index").with(staff)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var link=org.jsoup.Jsoup.parse(board).select("#record-card-"+id+" a[href*='/EmergencyWorkspace/Examine']");
        assertThat(link).hasSize(1);
        assertThat(link.attr("href")).isEqualTo(BASE+"Examine?recordId="+id);
        mvc.perform(get(link.attr("href")).with(staff)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Hóa đơn đã thanh toán")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("action=\"/Admin/EmergencyWorkspace/AddPrescription\""))));
        mvc.perform(submit("UpdateTriage").param("triageLevel","1")).andExpect(flash().attributeExists("success"));
        mvc.perform(submit("SaveRecord").param("section","vitals").param("PulseRate","87"))
                .andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT PulseRate FROM dbo.MedicalRecords WHERE RecordID=? AND TriageLevel=1",id)).isEqualTo(87);
        int service=number("INSERT dbo.MedicalServices(ServiceName,BasePrice) OUTPUT inserted.ServiceID VALUES(?,100000)",marker);
        mvc.perform(submit("AddEmergencyService").param("ServiceId",""+service)).andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM dbo.RecordServices WHERE RecordID=?",id)).isZero();
        var finish="Discharge".equals(route)?submit("Discharge").param("conclusion",marker)
                :submit("Transfer").param("transferType",route).param("targetDeptId",""+dept).param("targetHospital",marker);
        mvc.perform(finish).andExpect(flash().attributeExists("success"));
        mvc.perform(submit("Discharge").param("conclusion","Gửi trùng")).andExpect(flash().attributeExists("error"));
        mvc.perform(get(BASE+"Index").with(staff))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("record-card-"+id+"\""))));
        mvc.perform(submit("UpdateTriage").param("triageLevel","2")).andExpect(flash().attributeExists("error"));
        String expected=switch(route) {case "ChuyenKhoa"->"Nhập viện"; case "ChuyenVien"->"Chuyển viện"; default->"Xuất viện";};
        assertThat(db.queryForObject("SELECT RecordType FROM dbo.MedicalRecords WHERE RecordID=?",String.class,id)).isEqualTo(expected);
        assertThat(db.queryForMap("SELECT * FROM dbo.Invoices WHERE InvoiceID=?",invoice)).isEqualTo(original);
        assertThat(db.queryForList("SELECT * FROM dbo.InvoiceDetails WHERE InvoiceID=?",invoice)).isEqualTo(lines);
    }

    @Test void departmentalHandoffPersistsDestination() throws Exception {
        mvc.perform(submit("Transfer").param("transferType","ChuyenKhoa").param("targetDeptId",""+dept).param("transferReason",marker))
            .andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT TargetDeptId FROM dbo.MedicalRecords WHERE RecordID=?",id)).isEqualTo(dept);
    }

    @Test void externalHandoffPersistsHospital() throws Exception {
        mvc.perform(submit("Transfer").param("transferType","ChuyenVien").param("targetHospital",marker))
             .andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT Conclusion FROM dbo.MedicalRecords WHERE RecordID=?",String.class,id)).contains(marker);
    }

    @Test void examineRendersRealFormIdentifiersAndAllowsCancelingUnstartedClsOrder() throws Exception {
        int service=number("INSERT dbo.MedicalServices(ServiceName,BasePrice) OUTPUT inserted.ServiceID VALUES(?,100000)",marker);
        int medicine=number("INSERT dbo.Medicines(MedicineName,StockQuantity,Price,IsActive) OUTPUT inserted.MedicineID VALUES(?,12,5000,1)",marker);
        String html=mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+id)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var doc=org.jsoup.Jsoup.parse(html);
        assertThat(doc.select("form[action*='/Admin/EmergencyWorkspace/'] input[name=RecordId]")
                .stream().map(el->el.val())).allMatch(v->(""+id).equals(v));
        assertThat(doc.select("form[action*='/Admin/EmergencyWorkspace/'] input[name=recordId]")
                .stream().map(el->el.val())).allMatch(v->(""+id).equals(v));
        assertThat(doc.selectFirst("#identifyPatientModal input[name=patientId]").val()).isEqualTo(""+patient);
        assertThat(doc.selectFirst("select[name=ServiceId] option[value="+service+"]")).isNotNull();
        assertThat(doc.selectFirst("select[name=MedicineIds] option[value="+medicine+"]")).isNotNull();
        assertThat(doc.selectFirst("select[name=targetDeptId] option[value="+dept+"]")).isNotNull();

        mvc.perform(submit("AddEmergencyService").param("ServiceId",""+service).param("Note","Chụp gấp"))
                .andExpect(flash().attributeExists("success"));
        int rsId=number("SELECT RS_ID FROM dbo.RecordServices WHERE RecordID=? AND ServiceID=?",id,service);
        assertThat(amount()).isEqualTo(250000);
        mvc.perform(submit("DeleteEmergencyService").param("rsId",""+rsId)).andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT COUNT(*) FROM dbo.RecordServices WHERE RS_ID=?",rsId)).isZero();
        assertThat(amount()).isEqualTo(150000);

        mvc.perform(submit("AddEmergencyService").param("ServiceId",""+service)).andExpect(flash().attributeExists("success"));
        int startedId=number("SELECT RS_ID FROM dbo.RecordServices WHERE RecordID=? AND ServiceID=?",id,service);
        var lab=employee(Workspace.LAB);
        mvc.perform(post("/Admin/LabWorkspace/AcceptRequest").with(lab).with(csrf()).param("rsId",""+startedId))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(submit("DeleteEmergencyService").param("rsId",""+startedId)).andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM dbo.RecordServices WHERE RS_ID=?",startedId)).isOne();
        var out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(4,4,1), "png", out);
        var scan = new org.springframework.mock.web.MockMultipartFile("imageFiles","xray.png","image/png",out.toByteArray());
        mvc.perform(multipart("/Admin/LabWorkspace/SubmitResult").file(scan).with(lab).with(csrf()).param("rsId",""+startedId)
                .param("resultValue","Bình thường"))
                .andExpect(flash().attributeExists("success"));

        String afterLab=mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+id)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var imageUrl = db.queryForObject("SELECT ResultImages FROM dbo.RecordServices WHERE RS_ID=?",String.class,startedId);
        assertThat(imageUrl).startsWith("/lab-results/");
        assertThat(afterLab).contains(imageUrl);
        mvc.perform(get(imageUrl).with(staff)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));

        mvc.perform(submit("Discharge").param("conclusion",marker)).andExpect(flash().attributeExists("success"));
        String readOnlyHtml=mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+id)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var finishedDoc=org.jsoup.Jsoup.parse(readOnlyHtml);
        assertThat(finishedDoc.text()).contains("Chế độ chỉ xem");
        assertThat(finishedDoc.select("form[action$='/AddEmergencyService'], form[action$='/AddPrescription'], button[data-target='#dischargeModal']")).isEmpty();
    }
}
