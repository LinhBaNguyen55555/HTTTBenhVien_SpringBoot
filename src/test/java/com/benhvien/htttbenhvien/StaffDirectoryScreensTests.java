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
class StaffDirectoryScreensTests {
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

    @Test void employeeScreensAndPublishedPortraitFollowProfileChanges() throws Exception {
        var admin=as(Workspace.ADMIN);
        String base="/Admin/Employee/";
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,tag);
        var image=new java.awt.image.BufferedImage(2,2,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var bytes=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image,"png",bytes);
        var file=new org.springframework.mock.web.MockMultipartFile("AvatarUpload","profile.png","image/png",bytes.toByteArray());
        mvc.perform(get(base+"Create").with(admin)).andExpect(content().string(containsString(tag)));
        mvc.perform(multipart(base+"Create").file(file).with(admin).with(csrf()).param("FullName",tag).param("DeptID",""+dept)
                .param("JobTitle","Bác sĩ").param("Gender","false").param("AcademicTitle","TS")).andExpect(flash().attributeExists("success"));
        int emp=db.queryForObject("SELECT EmpID FROM dbo.Employees WHERE FullName=?",Integer.class,tag);
        String avatar=db.queryForObject("SELECT AvatarUrl FROM dbo.Employees WHERE EmpID=?",String.class,emp);
        String url="/assets/img/imagedoctor/"+avatar;
        mvc.perform(get(base+"Index").with(admin).param("searchString",tag)).andExpect(content().string(containsString(url)))
                .andExpect(model().attribute("doctorCount",1));
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get(base+"Details/"+emp).with(admin)).andExpect(content().string(containsString("Nữ")));
        var edit=mvc.perform(get(base+"Edit/"+emp).with(admin)).andExpect(content().string(containsString(url))).andReturn();
        mvc.perform(post(base+"Edit/"+emp).with(admin).with(csrf()).param("EmpID",""+emp).param("FullName",tag).param("DeptID",""+dept)
               .param("JobTitle","Điều dưỡng").param("RemoveAvatar","true").param("version",(String)edit.getModelAndView().getModel().get("version")))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(get(base+"Index").with(admin).param("searchString",tag)).andExpect(model().attribute("nurseCount",1))
                .andExpect(content().string(containsString("default-avatar.jpg")));
        var deletion=mvc.perform(get(base+"Delete/"+emp).with(admin)).andExpect(content().string(containsString(tag))).andReturn();
        mvc.perform(post(base+"Delete").with(admin).with(csrf()).param("EmpID",""+emp)
                .param("version",(String)deletion.getModelAndView().getModel().get("version"))).andExpect(flash().attributeExists("success"));
        mvc.perform(get(base+"Index").with(as(Workspace.DOCTOR))).andExpect(status().isForbidden());
    }

    @Test void menuEditsAreReflectedOnThePublicHomepage() throws Exception {
        String base="/Admin/WebMenu/";
        var admin=as(Workspace.ADMIN);
        mvc.perform(get(base+"Create").with(admin)).andExpect(content().string(containsString("ParentId")));
        mvc.perform(post(base+"Create").with(admin).with(csrf()).param("MenuName",tag).param("MenuUrl","/Home/Index")
                .param("DisplayOrder","10")).andExpect(flash().attributeExists("success"));
        int parent=db.queryForObject("SELECT MenuID FROM dbo.WebMenus WHERE MenuName=?",Integer.class,tag);
        String name=tag+"-child",url="https://example.org/benh-vien";
        mvc.perform(post(base+"Create").with(admin).with(csrf()).param("MenuName",name).param("MenuUrl",url)
                .param("DisplayOrder","1").param("ParentId",""+parent).param("RoleRequired","all")).andExpect(flash().attributeExists("success"));
        int child=db.queryForObject("SELECT MenuID FROM dbo.WebMenus WHERE ParentID=?",Integer.class,parent);
        mvc.perform(get("/Home/Index")).andExpect(content().string(containsString(name))).andExpect(content().string(containsString(url)));
        mvc.perform(get(base+"Index").with(admin).param("searchString",tag)).andExpect(content().string(containsString("Tất cả")));
        mvc.perform(get(base+"Edit/"+child).with(admin)).andExpect(content().string(containsString(url)));
        mvc.perform(post(base+"Edit/"+child).with(admin).with(csrf()).param("MenuId",""+child).param("MenuName",name)
                .param("MenuUrl","/Contact/Index").param("ParentId",""+child)).andExpect(model().attributeExists("error"));
        mvc.perform(post(base+"Delete/"+parent).with(admin).with(csrf()).param("MenuId",""+parent)).andExpect(flash().attributeExists("error"));
        mvc.perform(post(base+"Edit/"+child).with(admin).with(csrf()).param("MenuId",""+child).param("MenuName",name)
                .param("MenuUrl","/Contact/Index")).andExpect(flash().attributeExists("success"));
        for(int id:new int[]{parent,child}){
            mvc.perform(get(base+"Delete/"+id).with(admin)).andExpect(content().string(containsString(tag)));
            mvc.perform(post(base+"Delete/"+id).with(admin).with(csrf()).param("MenuId",""+id)).andExpect(flash().attributeExists("success"));
        }
        mvc.perform(get("/Home/Index")).andExpect(content().string(org.hamcrest.Matchers.not(containsString(tag))));
        mvc.perform(get(base+"Index").with(as(Workspace.PATIENT))).andExpect(status().isForbidden());
    }

    @Test void draftPublicationRetainsImagesAndLiveReadCountOnEdit() throws Exception {
        String base="/Admin/Article/";
        var admin=as(Workspace.ADMIN);
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,tag);
        int author=db.queryForObject("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",Integer.class,tag,dept);
        var bytes=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2,2,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",bytes);
        var file=new org.springframework.mock.web.MockMultipartFile("ThumbnailFile","cover.png","image/png",bytes.toByteArray());
        String title="Điều dưỡng "+tag;
        String content="<p>Nội dung thử</p>";
        mvc.perform(get(base+"Create").with(admin)).andExpect(content().string(containsString("AuthorId")));
        mvc.perform(multipart(base+"Create").file(file).with(admin).with(csrf()).param("Title",title).param("Content",content)
                .param("Category","Sức khỏe").param("AuthorId",""+author)).andExpect(flash().attributeExists("success"));
        int id=db.queryForObject("SELECT ArticleID FROM dbo.Articles WHERE Title=?",Integer.class,title);
        String slug=db.queryForObject("SELECT Slug FROM dbo.Articles WHERE ArticleID=?",String.class,id);
        assertThat(slug).startsWith("dieu-duong-test-");
        String cover=db.queryForObject("SELECT ThumbnailUrl FROM dbo.Articles WHERE ArticleID=?",String.class,id);
        mvc.perform(get(cover)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get("/tin-tuc/"+slug)).andExpect(status().isNotFound());
        mvc.perform(get(base+"Index").with(admin).param("searchString",tag).param("categoryFilter","Sức khỏe").param("statusFilter","Draft"))
                .andExpect(content().string(containsString(title)));
        mvc.perform(get(base+"Details/"+id).with(admin)).andExpect(content().string(containsString(content)));
        mvc.perform(get(base+"Edit/"+id).with(admin)).andExpect(content().string(containsString(cover)));
        var update=post(base+"Edit/"+id).with(admin).with(csrf()).param("ArticleId",""+id).param("Title",title)
                .param("AuthorId",""+author).param("Content",content).param("Category","Sức khỏe").param("Status","Published");
        mvc.perform(update).andExpect(flash().attributeExists("success"));
        mvc.perform(get("/tin-tuc/"+slug)).andExpect(content().string(containsString(title))).andExpect(content().string(containsString(cover)));
        mvc.perform(update).andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT ViewCount FROM dbo.Articles WHERE ArticleID=?",Integer.class,id)).isOne();
        mvc.perform(get(base+"Delete/"+id).with(admin)).andExpect(content().string(containsString(title)));
        mvc.perform(post(base+"Delete").with(admin).with(csrf()).param("ArticleId",""+id)).andExpect(flash().attributeExists("success"));
        mvc.perform(get("/tin-tuc/"+slug)).andExpect(status().isNotFound());
    }

    @Test void preventsDeletingEmployeesReferencedByOrders() throws Exception {
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,tag);
        int doctor=db.queryForObject("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",Integer.class,tag,dept);
        int patient=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",Integer.class,tag);
        int record=db.queryForObject("INSERT dbo.MedicalRecords(PatientID,DoctorID,VisitDate) OUTPUT inserted.RecordID VALUES(?,?,GETDATE())",Integer.class,patient,doctor);
        db.update("INSERT dbo.Prescriptions(RecordID,DoctorID,CreateDate) VALUES(?,?,GETDATE())",record,doctor);
        var admin=as(Workspace.ADMIN);
        var form=mvc.perform(get("/Admin/Employee/Delete/"+doctor).with(admin)).andReturn();
        mvc.perform(post("/Admin/Employee/Delete/"+doctor).with(admin).with(csrf()).param("EmpID",""+doctor)
            .param("version",(String)form.getModelAndView().getModel().get("version"))).andExpect(flash().attributeExists("error"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Employees WHERE EmpID=?",Integer.class,doctor)).isOne();
    }

    @Test void adminCreatesAndEditsLinkedEmployeeAccount() throws Exception {
        var admin = as(Workspace.ADMIN);
        String base = "/Admin/Account/";
        int dept = db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)", Integer.class, tag);
        int emp = db.queryForObject("INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')", Integer.class, dept, tag);
        String empId = Integer.toString(emp);
        mvc.perform(get(base+"Create").with(admin)).andExpect(status().isOk()).andExpect(content().string(containsString(tag)))
                .andExpect(content().string(containsString("data-valmsg-for=\"Username\"")))
                .andExpect(content().string(containsString("jquery.validate.unobtrusive.min.js")));
        mvc.perform(get("/lib/jquery-validation/dist/jquery.validate.min.js")).andExpect(status().isOk());
        mvc.perform(get("/lib/jquery-validation-unobtrusive/jquery.validate.unobtrusive.min.js")).andExpect(status().isOk());
        var request = post(base+"Create").with(admin).with(csrf()).param("EmpId",empId)
                .param("Username",tag).param("RoleName","Doctor").param("Password","sample-one").param("IsActive","true");
        mvc.perform(request).andExpect(redirectedUrl(base+"Index"));
        mvc.perform(request).andExpect(model().attribute("error","Tên đăng nhập đã tồn tại."))
                .andExpect(content().string(containsString("Tên đăng nhập đã tồn tại.")))
                .andExpect(content().string(containsString(".card-header-gradient { background: linear-gradient")));
        mvc.perform(post(base+"Create").with(admin).with(csrf()).param("EmpId",empId).param("Username",tag+"2")
                .param("RoleName","Doctor").param("Password","sample-two")).andExpect(model().attribute("error","Nhân viên đã có tài khoản."));
        int id = db.queryForObject("SELECT AccountID FROM dbo.Accounts WHERE EmpID=?",Integer.class,emp);
        String saved = db.queryForObject("SELECT Password FROM dbo.Accounts WHERE AccountID=?",String.class,id);
        assertThat(saved.equals(HospitalAuthenticationProvider.legacyStaffHash("sample-one"))).isTrue();
        mvc.perform(get(base+"Edit/"+id).with(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString(".card-header-gradient { background: linear-gradient")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("role=\"alert\" class=\"text-danger mb-3\""))))
                .andExpect(content().string(containsString(tag))).andExpect(content().string(org.hamcrest.Matchers.not(containsString(saved))));
        mvc.perform(post(base+"Edit/"+id).with(admin).with(csrf()).param("EmpId",empId).param("AccountId",Integer.toString(id))
                .param("Username",tag+"2").param("RoleName","Nurse")).andExpect(redirectedUrl(base+"Index"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Accounts WHERE EmpID=? AND Username=? AND RoleName='Nurse' AND IsActive=0 AND Password=?",
                Integer.class,emp,tag+"2",saved)).isOne();
    }

    @Test void employeeCanUpdateOnlyTheirOwnProfileAfterCheckingPassword() throws Exception {
        int dept = db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)", Integer.class, tag);
        int emp = db.queryForObject("INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')", Integer.class, dept, tag);
        int id = db.queryForObject("INSERT dbo.Accounts(EmpID,Username,Password,RoleName,IsActive) OUTPUT inserted.AccountID VALUES(?,?,'fixture','Doctor',1)",Integer.class,emp,tag);
        var staff = authentication(UsernamePasswordAuthenticationToken.authenticated(
                new HospitalPrincipal(id,emp,null,tag,Workspace.DOCTOR),null,AuthorityUtils.createAuthorityList("ROLE_DOCTOR")));
        String path = "/Admin/Account/Profile";
        mvc.perform(get(path).with(staff)).andExpect(status().isOk()).andExpect(content().string(containsString(tag)));
        mvc.perform(get(path).with(as(Workspace.PATIENT))).andExpect(status().isForbidden());
        mvc.perform(post(path).with(staff).with(csrf()).param("FullName","Invalid change")
                .param("OldPassword","wrong").param("NewPassword","new")).andExpect(model().attribute("error","Mật khẩu cũ không chính xác."));
        assertThat(db.queryForObject("SELECT FullName FROM dbo.Employees WHERE EmpID=?",String.class,emp)).isEqualTo(tag);
        mvc.perform(post(path).with(staff).with(csrf()).param("FullName",tag+"2").param("EmpId","-1")
                .param("OldPassword","fixture").param("NewPassword","new").param("ConfirmNewPassword","new"))
                .andExpect(redirectedUrl(path));
        assertThat(db.queryForObject("SELECT FullName FROM dbo.Employees WHERE EmpID=?",String.class,emp)).isEqualTo(tag+"2");
        assertThat(HospitalAuthenticationProvider.matchesStaffPassword("new",
                db.queryForObject("SELECT Password FROM dbo.Accounts WHERE AccountID=?",String.class,id))).isTrue();
    }

    @Test void adminAccountSearchAndToggleAreRestrictedToAdministrators() throws Exception {
        requireTestDatabase();
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,tag);
        int emp=db.queryForObject("INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",Integer.class,dept,tag);
        int id=db.queryForObject("INSERT dbo.Accounts(EmpID,Username,Password,RoleName,IsActive) OUTPUT inserted.AccountID VALUES(?,?,'unused-test-value','Doctor',1)",Integer.class,emp,tag);
        var admin=as(Workspace.ADMIN);
        String base="/Admin/Account/";
        db.update("INSERT dbo.Employees(DeptID,FullName,JobTitle) VALUES(?,?,N'Bác sĩ')",dept,"Chưa cấp tài khoản "+tag);
        mvc.perform(get(base+"Create").with(admin)).andExpect(status().isOk())
            .andExpect(content().string(containsString("Chưa cấp tài khoản "+tag)));
        mvc.perform(get(base+"Index").with(admin).param("searchString",tag).param("roleFilter","Doctor"))
            .andExpect(content().string(containsString(tag))).andExpect(model().attribute("active",1L))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("unused-test-value"))));
        mvc.perform(post(base+"ToggleStatus/"+id).with(as(Workspace.DOCTOR)).with(csrf())).andExpect(status().isForbidden());
        for(boolean expected:new boolean[]{false,true}){
            mvc.perform(post(base+"ToggleStatus/"+id).with(admin).with(csrf())).andExpect(redirectedUrl(base+"Index"));
            assertThat(db.queryForObject("SELECT IsActive FROM dbo.Accounts WHERE AccountID=?",Boolean.class,id)).isEqualTo(expected);
        }
        mvc.perform(get(base+"Delete/"+id).with(admin)).andExpect(status().isOk())
            .andExpect(content().string(containsString(tag))).andExpect(content().string(containsString("Xác nhận xóa")));
        mvc.perform(post(base+"Delete/"+id).with(as(Workspace.DOCTOR)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(base+"Delete/"+id).with(admin)).andExpect(status().isForbidden());
        mvc.perform(post(base+"Delete/"+id).with(admin).with(csrf())).andExpect(redirectedUrl(base+"Index"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Accounts WHERE AccountID=?",Integer.class,id)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Employees WHERE EmpID=?",Integer.class,emp)).isOne();
    }
}
