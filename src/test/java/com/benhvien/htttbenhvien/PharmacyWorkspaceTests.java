package com.benhvien.htttbenhvien;

import com.benhvien.htttbenhvien.dto.response.PharmacyStock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.benhvien.htttbenhvien.security.*;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource("classpath:hospital-test.properties")
@Transactional
class PharmacyWorkspaceTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    private static final String BASE="/Admin/PharmacyWorkspace";
    String label="Kiểm thử "+UUID.randomUUID().toString().substring(0,8);
    int patient,doctor,record,prescription,medicine;

    @BeforeEach void setUp() {
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        patient=id("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",label);
        int dept=id("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",label);
        doctor=id("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",label,dept);
        record=id("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)",patient,doctor);
        prescription=id("INSERT dbo.Prescriptions(RecordID,DoctorID,Status,Note) OUTPUT inserted.PrescriptionID VALUES(?,?,'ChoCapPhat',?)",record,doctor,label);
        medicine=id("INSERT dbo.Medicines(MedicineName,Price,StockQuantity,Unit,ExpiryDate) OUTPUT inserted.MedicineID VALUES(?,12500,8,N'viên', DATEADD(day,10,GETDATE()))",label);
        db.update("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity,Dosage) VALUES(?,?,2,?)",prescription,medicine,label);
    }

    private int id(String sql,Object... params) {return db.queryForObject(sql,Integer.class,params);}

    @org.junit.jupiter.api.Test
    void insufficientSecondItemLeavesStockAndBillingUntouched() throws Exception {
        int second=id("INSERT dbo.Medicines(MedicineName,Price,StockQuantity) OUTPUT inserted.MedicineID VALUES(?,500,1)",label);
        db.update("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity) VALUES(?,?,2)",prescription,second);
        int third=id("INSERT dbo.Medicines(MedicineName,Price,StockQuantity) OUTPUT inserted.MedicineID VALUES(?,500,0)",label+" B");
        db.update("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity) VALUES(?,?,3)",prescription,third);
        var staff=authentication(UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(1,doctor,null,label,Workspace.PHARMACY),
                null,AuthorityUtils.createAuthorityList("ROLE_PHARMACY")));
        mvc.perform(post(BASE+"/PayAndDispensePrescription").with(staff).with(csrf()).param("prescriptionId",""+prescription))
                .andExpect(flash().attribute("error","Không đủ tồn kho: "+label+" (Cần: 2, Kho: 1), "+label+" B (Cần: 3, Kho: 0)"));
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(8);
        assertThat(id("SELECT COUNT(*) FROM dbo.Invoices WHERE RecordID=?",record)).isZero();
        assertThat(db.queryForObject("SELECT Status FROM dbo.Prescriptions WHERE PrescriptionID=?",String.class,prescription)).isEqualTo("ChoCapPhat");
    }

    @org.junit.jupiter.api.Test
    void twoPrescriptionsForSameDrugUsePaidQuantityOnceEvenInReverseOrder() throws Exception {
        int next=id("INSERT dbo.Prescriptions(RecordID,DoctorID,Status) OUTPUT inserted.PrescriptionID VALUES(?,?,'ChoCapPhat')",record,doctor);
        db.update("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity) VALUES(?,?,3)",next,medicine);
        int invoice=id("INSERT dbo.Invoices(RecordID,PatientID,PatientAmount,TotalAmount,Status) OUTPUT inserted.InvoiceID VALUES(?,?,62500,62500,'Paid')",record,patient);
        for(int qty:new int[]{2,3})
            db.update("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,Quantity,UnitPrice) VALUES(?,N'Thuốc',?,?,12500)",invoice,medicine,qty);
        var staff=authentication(UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(1,doctor,null,label,Workspace.PHARMACY),
                null,AuthorityUtils.createAuthorityList("ROLE_PHARMACY")));
        for(int rx:new int[]{next,prescription}) {
            mvc.perform(get(BASE+"/Index").with(staff)).andExpect(model().attribute("pendingPrescriptions",
                    org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.hasEntry("id",rx),org.hamcrest.Matchers.hasEntry("paid",1)))));
            mvc.perform(post(BASE+"/DispensePrescription").with(staff).with(csrf()).param("prescriptionId",""+rx))
                    .andExpect(flash().attributeExists("success"));
        }
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(3);
        assertThat(id("SELECT COUNT(*) FROM dbo.Invoices WHERE InvoiceID=? AND Status='Paid' AND PatientAmount=62500",invoice)).isOne();
    }

    @ParameterizedTest
    @ValueSource(strings={"short","missing","previous","lab","unpaid-short"})
    void incompleteCoverageCannotAuthorizeCollectionOrIssue(String mode) throws Exception {
        String status=mode.equals("unpaid-short")?"ChuaThanhToan":"DaThanhToan";
        int invoice=id("INSERT dbo.Invoices(RecordID,PatientID,PatientAmount,TotalAmount,Status) OUTPUT inserted.InvoiceID VALUES(?,?,25000,25000,?)",record,patient,status);
        db.update("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,Quantity,UnitPrice) VALUES(?,?,?,?,12500)",
                invoice,mode.equals("lab")?"Dịch vụ":"Thuốc",medicine,mode.endsWith("short")?1:2);
        if(mode.equals("missing")) {
            int other=id("INSERT dbo.Medicines(MedicineName,Price,StockQuantity) OUTPUT inserted.MedicineID VALUES(?,500,8)",label);
            db.update("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity) VALUES(?,?,1)",prescription,other);
        }
        if(mode.equals("previous")) {
            db.update("UPDATE dbo.Prescriptions SET Status='DaCapPhat' WHERE PrescriptionID=?",prescription);
            prescription=id("INSERT dbo.Prescriptions(RecordID,DoctorID,Status) OUTPUT inserted.PrescriptionID VALUES(?,?,'ChoCapPhat')",record,doctor);
            db.update("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity) VALUES(?,?,2)",prescription,medicine);
        }
        var staff=authentication(UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(1,doctor,null,label,Workspace.PHARMACY),
                null,AuthorityUtils.createAuthorityList("ROLE_PHARMACY")));
        mvc.perform(get(BASE+"/Index").with(staff)).andExpect(model().attribute("pendingPrescriptions",
                org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.hasEntry("id",prescription),org.hamcrest.Matchers.hasEntry("paid",-1)))));
        for(String action:new String[]{"/DispensePrescription","/PayAndDispensePrescription"})
            mvc.perform(post(BASE+action).with(staff).with(csrf()).param("prescriptionId",""+prescription))
                .andExpect(flash().attributeExists("error"));
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(8);
        assertThat(id("SELECT COUNT(*) FROM dbo.Invoices WHERE InvoiceID=? AND Status=? AND PatientAmount=25000",invoice,status)).isOne();
        assertThat(id("SELECT COUNT(*) FROM dbo.Prescriptions WHERE PrescriptionID=? AND Status='ChoCapPhat'",prescription)).isOne();
    }

    @ParameterizedTest
    @ValueSource(strings={"cash","paid","paid-legacy","pending-invoice"})
    void issuesStockAndCollectsPaymentExactlyOnce(String billing) throws Exception {
        boolean alreadyPaid=billing.startsWith("paid");
        String paidStatus=billing.equals("paid-legacy")?"Paid":"DaThanhToan";
        if(!billing.equals("cash")) {
            String status=alreadyPaid?paidStatus:"ChuaThanhToan";
            int invoice=id("INSERT dbo.Invoices(RecordID,PatientID,PatientAmount,TotalAmount,Status) OUTPUT inserted.InvoiceID VALUES(?,?,21000,25000,?)",record,patient,status);
            db.update("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,Quantity,UnitPrice) VALUES(?,N'Thuốc',?,2,12500)",invoice,medicine);
        }
        var staff=authentication(UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(1,doctor,null,label,Workspace.PHARMACY),
                null,AuthorityUtils.createAuthorityList("ROLE_PHARMACY")));
        mvc.perform(get(BASE+"/Index").with(staff)).andExpect(status().isOk()).andExpect(content().string(containsString(label)));
        if(billing.equals("cash")) mvc.perform(post(BASE+"/DispensePrescription").with(staff).with(csrf()).param("prescriptionId",""+prescription))
                .andExpect(flash().attributeExists("error"));
        if(alreadyPaid) mvc.perform(post(BASE+"/PayAndDispensePrescription").with(staff).with(csrf()).param("prescriptionId",""+prescription))
                .andExpect(flash().attributeExists("error"));
        String route=BASE+(alreadyPaid?"/DispensePrescription":"/PayAndDispensePrescription");
        mvc.perform(get(BASE+"/PrintPrescription/"+prescription).with(staff)).andExpect(status().isOk())
                .andExpect(content().string(containsString("ĐƠN THUỐC")))
                .andExpect(content().string(containsString("Chưa xác nhận cấp phát")));
        mvc.perform(post(route).with(staff).with(csrf()).param("prescriptionId",""+prescription)).andExpect(flash().attributeExists("success"));
        mvc.perform(get(BASE+"/PrintPrescription/"+prescription).with(staff))
                .andExpect(content().string(containsString("PHIẾU XUẤT THUỐC")));
        mvc.perform(post(route).with(staff).with(csrf()).param("prescriptionId",""+prescription)).andExpect(flash().attributeExists("error"));
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(6);
        assertThat(id("SELECT COUNT(*) FROM dbo.Invoices WHERE RecordID=? AND Status=?",record,paidStatus)).isOne();
        assertThat(id("SELECT CONVERT(int,PatientAmount) FROM dbo.Invoices WHERE RecordID=?",record)).isEqualTo(billing.equals("cash")?25000:21000);
        mvc.perform(get(BASE+"/Index").with(staff)).andExpect(content().string(containsString(BASE+"/PrintPrescription/"+prescription)));
        mvc.perform(get(BASE+"/PrintPrescription/"+prescription).with(staff)).andExpect(status().isOk()).andExpect(content().string(containsString(label)));
    }
    @ParameterizedTest
    @ValueSource(strings={"cash","paid"})
    void expiredSecondMedicineRejectsWholePrescriptionWithoutBillingOrStockChanges(String billing) throws Exception {
        int expired=id("INSERT dbo.Medicines(MedicineName,Price,StockQuantity,ExpiryDate) OUTPUT inserted.MedicineID VALUES(?,1000,5,DATEADD(day,-1,CONVERT(date,GETDATE())))",label+" hết hạn");
        db.update("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity) VALUES(?,?,1)",prescription,expired);
        Integer invoice=null;
        if(billing.equals("paid")) {
            invoice=id("INSERT dbo.Invoices(RecordID,PatientID,TotalAmount,PatientAmount,Status) OUTPUT inserted.InvoiceID VALUES(?,?,26000,26000,'Paid')",record,patient);
            db.update("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,Quantity,UnitPrice) VALUES(?,N'Thuốc',?,2,12500),(?,N'Thuốc',?,1,1000)",invoice,medicine,invoice,expired);
        }
        var clerk=authentication(UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(1,doctor,null,label,Workspace.PHARMACY),
                null,AuthorityUtils.createAuthorityList("ROLE_PHARMACY")));
        String route=billing.equals("paid")?"/DispensePrescription":"/PayAndDispensePrescription";
        mvc.perform(post(BASE+route).with(clerk).with(csrf()).param("prescriptionId",""+prescription))
                .andExpect(flash().attribute("error","Không thể cấp phát thuốc đã hết hạn: "+label+" hết hạn."));
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(8);
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",expired)).isEqualTo(5);
        assertThat(db.queryForObject("SELECT Status FROM dbo.Prescriptions WHERE PrescriptionID=?",String.class,prescription)).isEqualTo("ChoCapPhat");
        assertThat(id("SELECT COUNT(*) FROM dbo.Invoices WHERE RecordID=?",record)).isEqualTo(invoice==null?0:1);
        if(invoice!=null) assertThat(db.queryForObject("SELECT Status FROM dbo.Invoices WHERE InvoiceID=?",String.class,invoice)).isEqualTo("Paid");
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints={0,1})
    void medicineRemainsUsableThroughPrintedExpiryDay(int days) throws Exception {
        db.update("UPDATE dbo.Medicines SET ExpiryDate=DATEADD(day,?,CONVERT(date,GETDATE())) WHERE MedicineID=?",days,medicine);
        var clerk=authentication(UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(1,doctor,null,label,Workspace.PHARMACY),
                null,AuthorityUtils.createAuthorityList("ROLE_PHARMACY")));
        mvc.perform(post(BASE+"/PayAndDispensePrescription").with(clerk).with(csrf()).param("prescriptionId",""+prescription))
                .andExpect(flash().attributeExists("success"));
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(6);
    }

    @org.junit.jupiter.api.Test
    void alertsKeepTheLowStockThresholdSeparateFromTheExpiryDate() throws Exception {
        db.update("UPDATE dbo.Medicines SET StockQuantity=50, ExpiryDate=DATEADD(day,120,GETDATE()) WHERE MedicineID=?", medicine);
        var staff = authentication(UsernamePasswordAuthenticationToken.authenticated(
                new HospitalPrincipal(1,doctor,null,label,Workspace.PHARMACY),
                null,AuthorityUtils.createAuthorityList("ROLE_PHARMACY")));
        var model = mvc.perform(get(BASE + "/Index").with(staff)).andExpect(status().isOk())
                .andReturn().getModelAndView().getModel();
        var low = ((java.util.List<?>)model.get("lowStockMedicines")).stream().map(PharmacyStock.class::cast)
                .filter(row -> label.equals(row.MedicineName())).toList();
        assertThat(low).hasSize(1);
        assertThat(low.getFirst().StockQuantity()).isEqualTo(50);
        assertThat(low.getFirst().Price()).isEqualByComparingTo("12500");
        for (String group : java.util.List.of("expiringMedicines", "expiredMedicines")) {
            assertThat(((java.util.List<?>)model.get(group)).stream().map(PharmacyStock.class::cast)
                    .noneMatch(row -> label.equals(row.MedicineName()))).isTrue();
        }
    }
}
