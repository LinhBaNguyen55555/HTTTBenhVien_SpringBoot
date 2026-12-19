package com.benhvien.htttbenhvien;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import java.util.UUID;
import java.math.BigDecimal;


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

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(locations="classpath:hospital-test.properties",properties="hospital.separate-prescription-payments=true")
class PrescriptionSqlTests {
    private static final String BASE="/Admin/DoctorWorkspace/";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired jakarta.persistence.EntityManager entityManager;
    String name="Kiểm thử "+UUID.randomUUID().toString().substring(0,8);
    int patient,doctor,dept,app,record,service;
    RequestPostProcessor staff;

    private int number(String sql,Object... args){return db.queryForObject(sql,Integer.class,args);}
    private RequestPostProcessor asDoctor(int id) {
        var p=new HospitalPrincipal(1,id,null,name,Workspace.DOCTOR);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(p,null,AuthorityUtils.createAuthorityList("ROLE_DOCTOR")));
    }
    @BeforeEach void setUp() throws Exception {
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
        // Test setup must never install or alter a database schema.
        assertThat(number("SELECT COUNT(*) FROM sys.tables WHERE object_id IN (OBJECT_ID('dbo.PrescriptionPayments'),OBJECT_ID('dbo.PrescriptionPaymentDetails'))"))
                .as("CSDL test cần có sẵn hai bảng phiếu thu thuốc; không tự tạo cấu trúc.").isEqualTo(2);
        patient=number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",name);
        dept=number("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",name);
        doctor=number("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",name,dept);
        app=number("INSERT dbo.Appointments(DoctorID,PatientID,AppDate,TimeSlot,Status,Reason) OUTPUT inserted.AppID VALUES(?,?,DATEADD(day,1,CONVERT(date,GETDATE())),'10:00','Confirmed',?)",doctor,patient,name);
        service=number("INSERT dbo.MedicalServices(ServiceName,BasePrice) OUTPUT inserted.ServiceID VALUES(?,100000)",name);
        staff=asDoctor(doctor);
        mvc.perform(get(BASE+"Examine").with(staff).param("appId",""+app)).andExpect(status().isOk()).andExpect(content().string(containsString(name)));
        record=number("SELECT RecordID FROM dbo.MedicalRecords WHERE AppointmentID=?",app);
    }

    MockHttpServletRequestBuilder action(String action) {return post(BASE+action).with(staff).with(csrf()).param("RecordId",""+record).param("recordId",""+record);}
    private void addOrder() throws Exception {
        mvc.perform(action("AddRecordService").param("ServiceId",""+service).param("Note",name)).andExpect(flash().attributeExists("success"));
    }
    private int invoice,med;
    private void paidLab() throws Exception {
        addOrder();
        invoice=number("SELECT InvoiceID FROM dbo.Invoices WHERE RecordID=?",record);
        db.update("UPDATE dbo.Invoices SET Status='Paid',PaymentDate='20250101',PaymentMethod=N'Chuyển khoản' WHERE InvoiceID=?",invoice);
        med=number("INSERT dbo.Medicines(MedicineName,Price,StockQuantity,Unit) OUTPUT inserted.MedicineID VALUES(?,12500,10,N'viên')",name);
    }
    private void unchanged() {
        assertThat(number("SELECT COUNT(*) FROM dbo.Invoices WHERE RecordID=? AND InvoiceID=? AND Status='Paid' AND PatientAmount=250000 AND TotalAmount=250000 AND PaymentDate='20250101' AND PaymentMethod=N'Chuyển khoản'",record,invoice)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.InvoiceDetails WHERE InvoiceID=?",invoice)).isEqualTo(2);
        assertThat(number("SELECT COUNT(*) FROM dbo.InvoiceDetails WHERE InvoiceID=? AND ItemType=N'Thuốc'",invoice)).isZero();
    }
    private MockHttpServletRequestBuilder rx(String route,int quantity) {
        return action(route).param("MedicineIds[]",""+med).param("Quantities[]",""+quantity).param("Dosages[]","mẫu");
    }
    private int prescribe() throws Exception {

        mvc.perform(rx("AddPrescription",2)).andExpect(flash().attributeExists("success"));
        int id=number("SELECT PrescriptionID FROM dbo.Prescriptions WHERE RecordID=?",record);

        assertThat(number("SELECT COUNT(*) FROM dbo.PrescriptionPayments WHERE PrescriptionID=? AND InvoiceID=? AND PaymentDate IS NULL",id,invoice)).isOne();
        unchanged();
        return id;
    }
    @Test void cancellingSupplementLeavesLabIntact() throws Exception {
        paidLab();
        int id=prescribe();
        mvc.perform(action("DeletePrescription").param("id",""+id)).andExpect(flash().attributeExists("success"));

        assertThat(number("SELECT COUNT(*) FROM dbo.PrescriptionPayments WHERE PrescriptionID=?",id)).isZero();
        assertThat(number("SELECT COUNT(*) FROM dbo.Prescriptions WHERE RecordID=?",record)).isZero();
        unchanged();
    }
    @Test void collectOnlyRevisedMedicineAmountAndIssueOnce() throws Exception {
        paidLab();
        int id=prescribe();
        mvc.perform(rx("EditPrescription",3).param("PrescriptionId",""+id)).andExpect(flash().attributeExists("success"));
        unchanged();
        var clerk=authentication(UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(2,doctor,null,name,Workspace.PHARMACY),
                null,AuthorityUtils.createAuthorityList("ROLE_PHARMACY")));
        String url="/Admin/PharmacyWorkspace/PayAndDispensePrescription";
        mvc.perform(post(url).with(clerk).with(csrf()).param("prescriptionId",""+id).param("expectedAmount","25000"))
                .andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM dbo.PrescriptionPaymentDetails WHERE PrescriptionID=?",id)).isZero();
        assertThat(number("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",med)).isEqualTo(10);
        for(String result:new String[]{"success","error"})
            mvc.perform(post(url).with(clerk).with(csrf()).param("prescriptionId",""+id).param("expectedAmount","37500"))
                    .andExpect(flash().attributeExists(result));
        assertThat(number("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",med)).isEqualTo(7);
        assertThat(number("SELECT COUNT(*) FROM dbo.PrescriptionPayments WHERE PrescriptionID=? AND InvoiceID=? AND TotalAmount=37500 AND PaymentDate IS NOT NULL AND CollectedBy=?",id,invoice,doctor)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.PrescriptionPaymentDetails WHERE PrescriptionID=? AND MedicineID=? AND Quantity=3 AND UnitPrice=12500",id,med)).isOne();
        var admin=authentication(UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(3,doctor,null,name,Workspace.ADMIN),
                null,AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
        var dashboard=mvc.perform(get("/Admin/Home/Index").with(admin)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var receipt=org.jsoup.Jsoup.parse(dashboard).select("tr").stream()
                .filter(row->row.text().contains(name) && row.text().contains("37.500")).findFirst().orElseThrow();
        assertThat(receipt.text()).contains("Đã thu").doesNotContain("Chờ thu");
        db.update("UPDATE dbo.Medicines SET Price=99000 WHERE MedicineID=?",med);
        mvc.perform(get("/Admin/PharmacyWorkspace/PrintPrescription/"+id).with(clerk))
           .andExpect(status().isOk()).andExpect(content().string(containsString("37.500")))
           .andExpect(content().string(containsString("Hóa đơn gốc #"+invoice)));
        unchanged();
    }
    @Test void expiredSupplementCannotCollectOrAlterOriginalLabInvoice() throws Exception {
        paidLab();
        int id=prescribe();
        db.update("UPDATE dbo.Medicines SET ExpiryDate=DATEADD(day,-1,CONVERT(date,GETDATE())) WHERE MedicineID=?",med);
        var clerk=authentication(UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(2,doctor,null,name,Workspace.PHARMACY),
                null,AuthorityUtils.createAuthorityList("ROLE_PHARMACY")));
        mvc.perform(post("/Admin/PharmacyWorkspace/PayAndDispensePrescription").with(clerk).with(csrf())
                .param("prescriptionId",""+id).param("expectedAmount","25000"))
                .andExpect(flash().attribute("error","Không thể cấp phát thuốc đã hết hạn: "+name+"."));
        assertThat(number("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",med)).isEqualTo(10);
        assertThat(number("SELECT COUNT(*) FROM dbo.PrescriptionPayments WHERE PrescriptionID=? AND PaymentDate IS NULL",id)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.PrescriptionPaymentDetails WHERE PrescriptionID=?",id)).isZero();
        assertThat(db.queryForObject("SELECT Status FROM dbo.Prescriptions WHERE PrescriptionID=?",String.class,id)).isEqualTo("ChoCapPhat");
        unchanged();
    }

}
