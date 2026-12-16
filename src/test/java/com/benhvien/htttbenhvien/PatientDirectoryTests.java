package com.benhvien.htttbenhvien;

import com.benhvien.htttbenhvien.security.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.UUID;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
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
class PatientDirectoryTests {
    static final String BASE="/Admin/Patient/";
    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    String tag=UUID.randomUUID().toString().substring(0,8);
    String name="Bệnh nhân thử "+tag;
    RequestPostProcessor reception=staff(Workspace.RECEPTION,1);

    @BeforeEach void verifyDatabase() {
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
    }

    private RequestPostProcessor staff(Workspace role,int id) {
        var person=new HospitalPrincipal(1,id,null,"Nhân viên thử",role);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(person,null,AuthorityUtils.createAuthorityList("ROLE_"+role)));
    }

    private MockMultipartHttpServletRequestBuilder form(String action,MockMultipartFile image) {
        var form=multipart(BASE+action);
        if(image!=null) form.file(image);
        return form.with(reception).with(csrf()).param("FullName",name).param("Phone","0900000000")
                .param("CitizenId","TEST"+tag).param("Dob","1980-04-21").param("Gender","false")
                .param("FamilyMedicalHistory","Tiền sử mẫu").param("Notes","Ghi chú thử");
    }

    @Value("${hospital.patient-avatars:.local/patient-avatars}") Path avatars;

    @Test void servesLegacyAvifWithoutOperatingSystemMimeRegistration() throws Exception {
        Files.createDirectories(avatars);
        Path image = Files.createTempFile(avatars,"test-avatar-", ".avif");
        try {
            byte[] header = java.util.HexFormat.of().parseHex("0000001c667479706176696600000000617669666d6966316d696166");
            Files.write(image,header);
            int id=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender,AvatarUrl) OUTPUT inserted.PatientID VALUES(?,'19800101',0,?)",
                    Integer.class,name,image.getFileName().toString());
            mvc.perform(get(BASE+"Avatar/"+id).with(reception))
                    .andExpect(status().isOk()).andExpect(content().contentType("image/avif"))
                    .andExpect(content().bytes(header));
        } finally {
            Files.deleteIfExists(image);
        }
    }

    @Test void managesStaffPatientAndAvatarThroughOriginalForms() throws Exception {
        mvc.perform(get(BASE+"Create").with(reception)).andExpect(status().isOk())
                .andExpect(content().string(containsString("multipart/form-data")));
        mvc.perform(post(BASE+"Create").with(csrf()).with(reception).param("FullName",name))
                .andExpect(status().isOk()).andExpect(content().string(containsString(name)));
        var bytes=new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2,2,BufferedImage.TYPE_INT_RGB),"png",bytes);
        var image=new MockMultipartFile("AvatarUpload","sample.png","image/png",bytes.toByteArray());
        mvc.perform(form("Create",image)).andExpect(flash().attributeExists("success"));
        int id=db.queryForObject("SELECT PatientID FROM dbo.Patients WHERE CitizenID=?",Integer.class,"TEST"+tag);
        String code=db.queryForObject("SELECT PatientCode FROM dbo.Patients WHERE PatientID=?",String.class,id);
        assertThat(code).matches("BN[0-9]{6}-[0-9]{4}");
        mvc.perform(get(BASE+"Index").with(staff(Workspace.CASHIER,1)).param("searchString",code))
                .andExpect(content().string(containsString(name)));
        mvc.perform(get(BASE+"Details/"+id).with(reception)).andExpect(content().string(containsString("Tiền sử mẫu")));
        mvc.perform(get(BASE+"Avatar/"+id).with(reception)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get(BASE+"Edit/"+id).with(reception)).andExpect(status().isOk()).andExpect(content().string(containsString("1980-04-21")));
        mvc.perform(form("Edit",null).param("PatientId",""+id).param("RemoveAvatar","true").param("PatientCode","MA-GIA"))
                .andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT PatientCode FROM dbo.Patients WHERE PatientID=?",String.class,id)).isEqualTo(code);
        assertThat(db.queryForObject("SELECT AvatarUrl FROM dbo.Patients WHERE PatientID=?",String.class,id)).isNull();
        mvc.perform(get(BASE+"Delete/"+id).with(reception)).andExpect(status().isOk()).andExpect(content().string(containsString(name)));
        mvc.perform(post(BASE+"Delete").with(reception).with(csrf()).param("PatientId",""+id)).andExpect(flash().attributeExists("success"));
        mvc.perform(get(BASE+"Details/"+id).with(reception)).andExpect(status().isNotFound());
    }

    @Test void doctorsSeeOnlyAssignedPatientsAndLinkedHistorySurvivesDeletion() throws Exception {
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,name);
        int doctor=db.queryForObject("INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",Integer.class,dept,name);
        int own=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',0)",Integer.class,name);
        int outsider=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",Integer.class,name+" ngoài");
        db.update("INSERT dbo.MedicalRecords(PatientID,DoctorID) VALUES(?,?)",own,doctor);
        var principal=staff(Workspace.DOCTOR,doctor);
        mvc.perform(get(BASE+"Index").with(principal).param("searchString",tag)).andExpect(content().string(containsString(name)))
           .andExpect(content().string(not(containsString(name+" ngoài"))));
        mvc.perform(get(BASE+"Details/"+own).with(principal)).andExpect(status().isOk());
        for(String screen:new String[]{"Details","Edit","Delete","Avatar"})
            mvc.perform(get(BASE+screen+"/"+outsider).with(principal)).andExpect(status().isNotFound());
        mvc.perform(get(BASE+"Index").with(staff(Workspace.PHARMACY,1))).andExpect(status().isForbidden());
        mvc.perform(post(BASE+"Delete/"+own).with(reception).with(csrf())).andExpect(flash().attributeExists("error"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=?",Integer.class,own)).isOne();
    }
}
