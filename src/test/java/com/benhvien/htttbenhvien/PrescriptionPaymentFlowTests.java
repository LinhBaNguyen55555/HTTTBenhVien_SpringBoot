package com.benhvien.htttbenhvien;

import com.benhvien.htttbenhvien.repository.RevenueRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import java.util.UUID;
import java.math.BigDecimal;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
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
class PrescriptionPaymentFlowTests {
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.benhvien.htttbenhvien.service.PrescriptionPayments receipts;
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
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.benhvien.htttbenhvien.service.RevenueSource revenue;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    RevenueRepository revenueRepository;

    @Test void reportAddsOnlyCollectedDrugAmountInItsOwnMonth() throws Exception {
        paidLab();
        var admin=authentication(UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(3,doctor,null,name,Workspace.ADMIN),
                null,AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
        java.util.function.IntFunction<BigDecimal> monthly=month->{
            try {
                return (BigDecimal)mvc.perform(get("/Admin/FinancialReport").with(admin).param("timeRange","custom_month")
                        .param("month",""+month).param("year","2025")).andExpect(status().isOk())
                        .andReturn().getModelAndView().getModel().get("totalRevenue");
            } catch(Exception e) { throw new AssertionError(e); }
        };
        var january=monthly.apply(1);
        var february=monthly.apply(2);
        when(receipts.enabled()).thenReturn(true);
        // Supply rows inline without installing or writing the proposed receipt tables.
        String source=revenueRepository.transactions(true).replace("dbo.PrescriptionPayments pp","""
            (SELECT %d InvoiceID,1 PrescriptionID,CONVERT(decimal(18,2),37500) TotalAmount,
                    CONVERT(datetime2,'20250201') PaymentDate,N'Tiền mặt tại nhà thuốc' PaymentMethod
             UNION ALL SELECT %d,2,12500,NULL,NULL) pp
            """.formatted(invoice,invoice));
        doReturn(source).when(revenueRepository).transactions(true);
        // This fixture supplies receipts only. PaymentLedgerTests covers outstanding debt with real tables.
        doReturn(BigDecimal.ZERO).when(revenue).outstanding();
        assertThat(monthly.apply(1)).isEqualByComparingTo(january);
        assertThat(monthly.apply(2)).isEqualByComparingTo(february.add(new BigDecimal("37500")));
        mvc.perform(get("/Admin/Home/Index").with(admin)).andExpect(status().isOk());
        unchanged();
    }

    @Test void originalInvoiceWithSupplementCannotBeOverwrittenOrDeleted() throws Exception {
        paidLab();
        when(receipts.linked(invoice)).thenReturn(true);
        var admin=authentication(UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(3,doctor,null,name,Workspace.ADMIN),
                null,AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
        for(String page:new String[]{"Edit","Delete"})
            mvc.perform(post("/Admin/Invoice/"+page+"/"+invoice).with(admin).with(csrf())
                    .param("RecordId",""+record).param("PatientId",""+patient).param("Status","ChuaThanhToan"))
                    .andExpect(flash().attributeExists("error"));
        verify(receipts,times(2)).linked(invoice);
        unchanged();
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
        when(receipts.enabled()).thenReturn(true);
        mvc.perform(rx("AddPrescription",2)).andExpect(flash().attributeExists("success"));
        int id=number("SELECT PrescriptionID FROM dbo.Prescriptions WHERE RecordID=?",record);
        verify(receipts).open(id,invoice);
        when(receipts.pending(id,invoice)).thenReturn(true);
        unchanged();
        return id;
    }
    @Test void printShowsCollectedAmountEvenAfterCatalogPriceChanges() throws Exception {
        paidLab();
        int id=prescribe();
        db.update("UPDATE dbo.Medicines SET Price=99000 WHERE MedicineID=?",med);
        doAnswer(call->{
            java.util.List<java.util.Map<String,Object>> rows=call.getArgument(0);
            rows.getFirst().put("supplement",true);
            rows.getFirst().put("paid",1);
            rows.getFirst().put("receiptDate",java.sql.Timestamp.valueOf("2025-02-01 10:00:00"));
            return null;
        }).when(receipts).decorate(anyList());
        when(receipts.receiptLines(id)).thenReturn(java.util.List.of(java.util.Map.of(
                "MedicineID",med,"MedicineName",name,"Price",new BigDecimal("12500"),"Quantity",2,
                "Unit","viên","Dosage","mẫu","lineTotal",new BigDecimal("25000"),
                "MedicineCode","M01","amount",new BigDecimal("25000"))));
        mvc.perform(get("/Admin/Prescription/Details/"+id).with(staff)).andExpect(status().isOk())
                .andExpect(model().attribute("total",new BigDecimal("25000")))
                .andExpect(content().string(containsString("12.500")));
        mvc.perform(get("/Admin/PharmacyWorkspace/PrintPrescription/"+id).with(staff))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Hóa đơn gốc #"+invoice)))
                .andExpect(content().string(containsString("01/02/2025 10:00")))
                .andExpect(model().attribute("total",new BigDecimal("25000")));
    }

    private org.jsoup.nodes.Document examine() throws Exception {
        String html=mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+record))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return org.jsoup.Jsoup.parse(html);
    }

    @Test void onlyPendingSupplementCanBeEditedAfterLabPayment() throws Exception {
        paidLab();
        assertThat(examine().select("button[data-target='#modalPrescription'][disabled]")).hasSize(1);
        int id=prescribe();
        when(receipts.openPrescriptions(invoice)).thenReturn(java.util.Set.of(id));
        var pending=examine();
        assertThat(pending.select("button[data-target='#modalPrescription'][disabled]")).isEmpty();
        assertThat(pending.select("button.btn-delete-prescription,button.btn-edit-prescription")).hasSize(2);
        when(receipts.openPrescriptions(invoice)).thenReturn(java.util.Set.of());
        assertThat(examine().select("button.btn-delete-prescription,button.btn-edit-prescription")).isEmpty();
        db.update("UPDATE dbo.Prescriptions SET Status='DaCapPhat' WHERE PrescriptionID=?",id);
        var issued=examine();
        assertThat(issued.select("button.btn-delete-prescription,button.btn-edit-prescription")).isEmpty();
        assertThat(issued.select("a[href$='/PrintPrescription/"+id+"']")).hasSize(1);
        unchanged();
    }

    @Test void directoryKeepsSupplementLinkedUntilCancellation() throws Exception {
        paidLab();
        when(receipts.enabled()).thenReturn(true);
        String directory="/Admin/Prescription/";
        mvc.perform(post(directory+"Create").with(staff).with(csrf()).param("RecordId",""+record)
                .param("DoctorId",""+doctor).param("MedicineIds",""+med).param("Quantities","2").param("Dosages","Mẫu"))
                .andExpect(status().is3xxRedirection());
        int id=number("SELECT PrescriptionID FROM dbo.Prescriptions WHERE RecordID=?",record);
        verify(receipts).open(id,invoice);
        when(receipts.pending(id,invoice)).thenReturn(true);
        mvc.perform(post(directory+"Edit").with(staff).with(csrf()).param("PrescriptionId",""+id)
                .param("RecordId",""+record).param("DoctorId",""+doctor).param("Status","DaCapPhat")
                .param("MedicineIds",""+med).param("Quantities","3").param("Dosages","Mẫu"))
                .andExpect(model().attributeExists("error"));
        assertThat(number("SELECT Quantity FROM dbo.PrescriptionDetails WHERE PrescriptionID=?",id)).isEqualTo(2);
        mvc.perform(post(directory+"Edit").with(staff).with(csrf()).param("PrescriptionId",""+id)
                .param("RecordId",""+record).param("DoctorId",""+doctor).param("Status","ChoCapPhat")
                .param("MedicineIds",""+med).param("Quantities","3").param("Dosages","Mẫu"))
                .andExpect(redirectedUrl(directory+"Details/"+id));
        assertThat(number("SELECT Quantity FROM dbo.PrescriptionDetails WHERE PrescriptionID=?",id)).isEqualTo(3);
        mvc.perform(post(directory+"Delete").with(staff).with(csrf()).param("PrescriptionId",""+id))
                .andExpect(flash().attributeExists("success"));
        verify(receipts).cancel(id,invoice);
        unchanged();
    }

    @Test void noSchemaLeavesPaidLabLocked() throws Exception {
        paidLab();
        mvc.perform(rx("AddPrescription",2)).andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM dbo.Prescriptions WHERE RecordID=?",record)).isZero();
        unchanged();
    }
    @Test void cancellingSupplementLeavesLabIntact() throws Exception {
        paidLab();
        int id=prescribe();
        mvc.perform(action("DeletePrescription").param("id",""+id)).andExpect(flash().attributeExists("success"));
        verify(receipts).cancel(id,invoice);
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
        verify(receipts,never()).settle(anyInt(),anyInt(),anyInt(),any(),anyList());
        assertThat(number("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",med)).isEqualTo(10);
        for(String result:new String[]{"success","error"})
            mvc.perform(post(url).with(clerk).with(csrf()).param("prescriptionId",""+id).param("expectedAmount","37500"))
                    .andExpect(flash().attributeExists(result));
        verify(receipts).settle(eq(id),eq(invoice),eq(doctor),argThat(a->a.compareTo(new BigDecimal("37500"))==0),
                argThat(lines->lines.size()==1 && lines.getFirst().get("Quantity").equals(3) && lines.getFirst().get("MedicineID").equals(med)));
        assertThat(number("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",med)).isEqualTo(7);
        unchanged();
    }
}
