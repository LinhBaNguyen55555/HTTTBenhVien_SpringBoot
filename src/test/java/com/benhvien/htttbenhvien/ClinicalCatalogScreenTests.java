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
class ClinicalCatalogScreenTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    final String tag="Test-"+UUID.randomUUID();
    final String service="/Admin/MedicalService/";
    final String supply="/Admin/MedicalSupply/";
    @BeforeEach void requireTestDatabase(){
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
    }
    RequestPostProcessor as(Workspace role){
        var principal=new HospitalPrincipal(1,1,null,tag,role);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(principal,null,AuthorityUtils.createAuthorityList("ROLE_"+role.name())));
    }
    @Test void serviceScreensAndPriceValidation() throws Exception {
        var lab=as(Workspace.LAB);
        mvc.perform(get(service+"Create").with(lab)).andExpect(content().string(containsString("BasePrice")));
        mvc.perform(post(service+"Create").with(lab).with(csrf()).param("ServiceName",tag).param("BasePrice","-1"))
           .andExpect(model().attributeExists("error")).andExpect(view().name("Areas/Admin/MedicalService/Create"));
        mvc.perform(post(service+"Create").with(lab).with(csrf()).param("ServiceName",tag).param("BasePrice","125000").param("Description",tag))
           .andExpect(redirectedUrl(service+"Index"));
        int id=db.queryForObject("SELECT ServiceID FROM dbo.MedicalServices WHERE ServiceName=?",Integer.class,tag);
        mvc.perform(get(service+"Index").with(lab).param("searchString",tag)).andExpect(content().string(containsString(tag)))
           .andExpect(content().string(containsString("125.000")));
        mvc.perform(get(service+"Details/"+id).with(lab)).andExpect(content().string(containsString("0 lần")));
        var edit=mvc.perform(get(service+"Edit/"+id).with(lab)).andExpect(content().string(containsString(tag))).andReturn();
        String token=(String)edit.getModelAndView().getModel().get("version");
        mvc.perform(post(service+"Edit/"+id).with(lab).with(csrf()).param("ServiceID",""+id).param("version",token)
           .param("ServiceName",tag).param("BasePrice","140000")).andExpect(redirectedUrl(service+"Index"));
        var delete=mvc.perform(get(service+"Delete/"+id).with(lab)).andExpect(content().string(containsString("140.000"))).andReturn();
        mvc.perform(post(service+"Delete").with(lab).with(csrf()).param("ServiceID",""+id)
           .param("version",(String)delete.getModelAndView().getModel().get("version"))).andExpect(flash().attributeExists("success"));
        mvc.perform(get(service+"Details/"+id).with(lab)).andExpect(status().isNotFound());
        mvc.perform(get(service+"Index").with(as(Workspace.PHARMACY))).andExpect(status().isForbidden());
    }

    @Test void supplyScreensAndFiltersRespectExpiryAndInventory() throws Exception {
        var pharmacy=as(Workspace.PHARMACY);
        mvc.perform(get(supply+"Create").with(pharmacy)).andExpect(content().string(containsString("StockQuantity")));
        mvc.perform(post(supply+"Create").with(pharmacy).with(csrf()).param("SupplyName",tag).param("Unit","Hộp")
            .param("UnitPrice","3500").param("StockQuantity","20").param("ExpiryDate","2020-05-10")).andExpect(redirectedUrl(supply+"Index"));
        int id=db.queryForObject("SELECT SupplyID FROM dbo.MedicalSupplies WHERE SupplyName=?",Integer.class,tag);
        for(String filter:java.util.List.of("expired","low"))
            mvc.perform(get(supply+"Index").with(pharmacy).param("searchString",tag).param("stockFilter",filter))
               .andExpect(content().string(containsString("10/05/2020"))).andExpect(content().string(containsString("3.500")));
        mvc.perform(get(supply+"Index").with(pharmacy).param("searchString",tag).param("stockFilter","out")).andExpect(model().attribute("rows",java.util.List.of()));
        mvc.perform(get(supply+"Details/"+id).with(pharmacy)).andExpect(content().string(containsString("HẾT HẠN")));
        var edit=mvc.perform(get(supply+"Edit/"+id).with(pharmacy)).andExpect(content().string(containsString("2020-05-10"))).andReturn();
        mvc.perform(post(supply+"Edit").with(pharmacy).with(csrf()).param("SupplyID",""+id).param("SupplyName",tag).param("StockQuantity","0")
           .param("version",(String)edit.getModelAndView().getModel().get("version"))).andExpect(redirectedUrl(supply+"Index"));
        var delete=mvc.perform(get(supply+"Delete").with(pharmacy).param("id",""+id)).andExpect(content().string(containsString(tag))).andReturn();
        mvc.perform(post(supply+"Delete/"+id).with(pharmacy).with(csrf()).param("SupplyID",""+id)
           .param("version",(String)delete.getModelAndView().getModel().get("version"))).andExpect(flash().attributeExists("success"));
        mvc.perform(get(supply+"Index").with(as(Workspace.LAB))).andExpect(status().isForbidden());
    }

    @Test void roomsAndBedsKeepTheirDepartmentAndOccupancy() throws Exception {
        String bed="/Admin/Bed/",room="/Admin/Room/";
        var admin=as(Workspace.ADMIN);
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,tag);
        int type=db.queryForObject("INSERT dbo.RoomTypes(RoomTypeName) OUTPUT inserted.RoomTypeID VALUES(?)",Integer.class,tag);
        String label=UUID.randomUUID().toString().substring(0,8);
        mvc.perform(get(room+"Create").with(admin)).andExpect(content().string(containsString(tag)));
        mvc.perform(post(room+"Create").with(admin).with(csrf()).param("DeptID",""+dept).param("RoomTypeID",""+type)
            .param("RoomNumber",label)).andExpect(flash().attributeExists("success"));
        int rid=db.queryForObject("SELECT RoomID FROM dbo.Rooms WHERE RoomNumber=?",Integer.class,label);
        mvc.perform(get(bed+"Create").with(admin)).andExpect(content().string(containsString(label)));
        mvc.perform(post(bed+"Create").with(admin).with(csrf()).param("RoomID",""+rid).param("BedNumber",label)
           .param("PricePerDay","300000").param("IsOccupied","true","false")).andExpect(flash().attributeExists("success"));
        int bid=db.queryForObject("SELECT BedID FROM dbo.Beds WHERE RoomID=?",Integer.class,rid);
        mvc.perform(get(room+"Details/"+rid).with(admin)).andExpect(content().string(containsString("1 giường")));
        mvc.perform(get(bed+"Details/"+bid).with(admin)).andExpect(content().string(containsString(tag)));
        for(String screen:java.util.List.of(room,bed)){
            mvc.perform(get(screen+"Index").with(admin).param("searchString",label)).andExpect(content().string(containsString(tag)));
            mvc.perform(get(screen+"Edit/"+(screen.equals(room)?rid:bid)).with(admin)).andExpect(content().string(containsString(label)));
            mvc.perform(get(screen+"Index").with(as(Workspace.PATIENT))).andExpect(status().isForbidden());
        }
        var roomEdit=mvc.perform(get(room+"Edit/"+rid).with(admin)).andReturn();
        String roomVersion=(String)roomEdit.getModelAndView().getModel().get("version");
        mvc.perform(post(room+"Edit/"+rid).with(admin).with(csrf()).param("RoomID",""+rid)
                .param("RoomNumber",label+"B").param("DeptID",""+dept).param("RoomTypeID",""+type).param("version",roomVersion))
            .andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT RoomNumber FROM dbo.Rooms WHERE RoomID=?",String.class,rid)).isEqualTo(label+"B");
        var edit=mvc.perform(get(bed+"Edit/"+bid).with(admin)).andReturn();
        mvc.perform(post(bed+"Edit/"+bid).with(admin).with(csrf()).param("BedID",""+bid).param("BedNumber",label).param("RoomID",""+rid)
           .param("PricePerDay","300000").param("IsOccupied","false").param("version",(String)edit.getModelAndView().getModel().get("version")))
           .andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT IsOccupied FROM dbo.Beds WHERE BedID=?",Boolean.class,bid)).isFalse();
        for(String screen:java.util.List.of(bed,room)){
            int id=screen.equals(bed)?bid:rid;
            var result=mvc.perform(get(screen+"Delete/"+id).with(admin)).andExpect(content().string(containsString(label))).andReturn();
            mvc.perform(post(screen+"Delete/"+id).with(admin).with(csrf()).param(screen.equals(bed)?"BedID":"RoomID",""+id)
               .param("version",(String)result.getModelAndView().getModel().get("version"))).andExpect(flash().attributeExists("success"));
        }
    }

    @Test void pharmacyCanUploadReadAndRetainMedicinePhotoOnPriceChange() throws Exception {
        String url="/Admin/Medicine/";
        var pharmacy=as(Workspace.PHARMACY);
        var image=new java.awt.image.BufferedImage(2,2,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var bytes=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image,"png",bytes);
        var file=new org.springframework.mock.web.MockMultipartFile("ImageFile","fixture.png","image/png",bytes.toByteArray());
        mvc.perform(get(url+"Create").with(pharmacy)).andExpect(content().string(containsString("previewImage")));
        mvc.perform(multipart(url+"Create").file(file).with(csrf()).with(pharmacy).param("MedicineName",tag)
                .param("Price","12000").param("StockQuantity","6").param("ExpiryDate","2019-01-03").param("ActiveIngredient","Mẫu"))
                .andExpect(flash().attributeExists("success"));
        int id=db.queryForObject("SELECT MedicineID FROM dbo.Medicines WHERE MedicineName=?",Integer.class,tag);
        mvc.perform(get(url+"Index").with(pharmacy).param("searchString",tag).param("stockFilter","expired"))
                .andExpect(content().string(containsString("03/01/2019"))).andExpect(content().string(containsString("/danh-muc/thuoc/anh?id="+id)));
        mvc.perform(get(url+"Details/"+id).with(pharmacy)).andExpect(content().string(containsString("12.000")));
        mvc.perform(get("/danh-muc/thuoc/anh").with(pharmacy).param("id",""+id)).andExpect(content().contentType("image/png"));
        var edit=mvc.perform(get(url+"Edit/"+id).with(pharmacy)).andExpect(content().string(containsString(tag))).andReturn();
        mvc.perform(post(url+"Edit").with(pharmacy).with(csrf()).param("MedicineID",""+id).param("MedicineName",tag)
                .param("Price","14000").param("StockQuantity","6").param("version",(String)edit.getModelAndView().getModel().get("version")))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(get("/danh-muc/thuoc/anh").with(pharmacy).param("id",""+id)).andExpect(content().contentType("image/png"));
        var delete=mvc.perform(get(url+"Delete/"+id).with(pharmacy)).andExpect(content().string(containsString("14.000"))).andReturn();
        mvc.perform(post(url+"Delete/"+id).with(pharmacy).with(csrf()).param("MedicineID",""+id)
               .param("version",(String)delete.getModelAndView().getModel().get("version"))).andExpect(flash().attributeExists("success"));
    }

    @Test void staffAndPatientLinksOpenTheirOwnSignInPages() throws Exception {
        mvc.perform(get("/Admin/Medicine/Index")).andExpect(redirectedUrl("/Admin/Account/Login"));
        mvc.perform(get("/Admin/Room/Index")).andExpect(redirectedUrl("/Admin/Account/Login"));
        mvc.perform(get("/Booking/Index")).andExpect(redirectedUrl("/Account/Login"));
        mvc.perform(get("/Profile/Index")).andExpect(redirectedUrl("/Account/Login"));
    }

    @Test void clinicalReferencesBlockDeletionEvenBeforeThereIsAnInvoice() throws Exception {
        var admin=as(Workspace.ADMIN);
        int patient=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",Integer.class,tag);
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,tag);
        int doctor=db.queryForObject("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",Integer.class,tag,dept);
        int record=db.queryForObject("INSERT dbo.MedicalRecords(PatientID,DoctorID,VisitDate) OUTPUT inserted.RecordID VALUES(?,?,GETDATE())",Integer.class,patient,doctor);
        int item=db.queryForObject("INSERT dbo.MedicalServices(ServiceName,BasePrice) OUTPUT inserted.ServiceID VALUES(?,100000)",Integer.class,tag);
        db.update("INSERT dbo.RecordServices(RecordID,DoctorID,ServiceID,Status) VALUES(?,?,?,N'Chờ thực hiện')",record,doctor,item);
        int med=db.queryForObject("INSERT dbo.Medicines(MedicineName,StockQuantity,Price) OUTPUT inserted.MedicineID VALUES(?,5,2000)",Integer.class,tag);
        int rx=db.queryForObject("INSERT dbo.Prescriptions(RecordID,DoctorID,CreateDate) OUTPUT inserted.PrescriptionID VALUES(?,?,GETDATE())",Integer.class,record,doctor);
        db.update("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity,Dosage) VALUES(?,?,1,?)",rx,med,tag);
        for(String screen:java.util.List.of("MedicalService","Medicine")){
            String base="/Admin/"+screen+"/";
            int id=screen.equals("Medicine")?med:item;
            var result=mvc.perform(get(base+"Delete/"+id).with(admin)).andExpect(content().string(containsString(tag))).andReturn();
            mvc.perform(post(base+"Delete/"+id).with(admin).with(csrf()).param(screen.equals("Medicine")?"MedicineID":"ServiceID",""+id)
               .param("version",(String)result.getModelAndView().getModel().get("version"))).andExpect(flash().attributeExists("error"));
            mvc.perform(get(base+"Details/"+id).with(admin)).andExpect(content().string(containsString("1 lần")));
        }
    }
}
