package com.benhvien.htttbenhvien;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties="GEMINI_API_KEY=")
@AutoConfigureMockMvc
@TestPropertySource("classpath:hospital-test.properties")
@Transactional
class PublicWebsiteTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired jakarta.persistence.EntityManager em;
    String sample=UUID.randomUUID().toString().substring(0,8);

    @BeforeEach void requireTestDb() {
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
    }

    @Test void departmentRejectsStaleDeleteAndAcceptsCurrentConfirmation() throws Exception {
        var admin=authentication(UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(1,1,null,sample,Workspace.ADMIN),
            null,AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
        String base="/Admin/Department/";
        int type=db.queryForObject("INSERT dbo.DeptTypes(DeptTypeName) OUTPUT inserted.DeptTypeID VALUES(?)",Integer.class,sample);
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName,DeptTypeID) OUTPUT inserted.DeptID VALUES(?,?)",Integer.class,sample,type);
        String old=(String)mvc.perform(get(base+"Edit/"+dept).with(admin)).andReturn().getModelAndView().getModel().get("version");
        mvc.perform(post(base+"Edit/"+dept).with(admin).with(csrf()).param("DeptID",""+dept)
                .param("DeptTypeID",""+type).param("DeptName",sample+" B").param("version",old))
            .andExpect(model().attribute("error","Vui lòng nhập Vị trí."));
        mvc.perform(post(base+"Edit/"+dept).with(admin).with(csrf()).param("DeptID",""+dept)
                .param("DeptTypeID",""+type).param("DeptName",sample+" B").param("Location","Tầng 3").param("version",old))
            .andExpect(flash().attributeExists("success"));
        mvc.perform(post(base+"Delete/"+dept).with(admin).with(csrf()).param("DeptID",""+dept).param("version",old))
            .andExpect(status().isConflict());
        assertThat(db.queryForObject("SELECT DeptName FROM dbo.Departments WHERE DeptID=?",String.class,dept)).isEqualTo(sample+" B");
        String current=(String)mvc.perform(get(base+"Delete/"+dept).with(admin)).andReturn().getModelAndView().getModel().get("version");
        mvc.perform(post(base+"Delete/"+dept).with(admin).with(csrf()).param("DeptID",""+dept).param("version",current))
            .andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Departments WHERE DeptID=?",Integer.class,dept)).isZero();
    }

    @Test void publicRoutesAndOriginalHero() throws Exception {
        db.update("INSERT dbo.WebMenus(MenuName,MenuURL,DisplayOrder) VALUES(?, '/', 0)",sample);
        for(String route:List.of("/","/Home/Index")) {
            mvc.perform(get(route)).andExpect(status().isOk()).andExpect(view().name("Home/Index"))
                    .andExpect(content().string(org.hamcrest.Matchers.startsWith("<!DOCTYPE html>")))
                    .andExpect(content().string(containsString("staff-10.webp")))
                    .andExpect(content().string(containsString("Trí - Đức - Chuyên - Tâm<br>Vươn tầm <span>Thế giới</span>")))
                    .andExpect(content().string(containsString("href=\"/Service/TongQuat\">Tìm hiểu dịch vụ")))
                    .andExpect(content().string(containsString("href=\"/Service/BangGia\"")))
                    .andExpect(model().attributeExists("latestNews","overview"))
                    .andExpect(content().string(containsString(sample)));
        }
        mvc.perform(get("/Home/Privacy")).andExpect(status().isOk()).andExpect(view().name("Home/Privacy"))
                .andExpect(content().string(containsString("Privacy Policy")));
        mvc.perform(get("/Home/Error")).andExpect(status().isOk()).andExpect(view().name("Shared/Error"))
                .andExpect(header().string("Cache-Control","no-store"))
                .andExpect(content().string(containsString("An error occurred while processing your request.")));
        for(String route:List.of("/About","/About/LichSu","/About/TamNhinSuMenh","/About/CoSoVatChat","/Doctor","/Specialty",
                "/Guide/QuyTrinh","/Guide/BaoHiem","/Guide/ThamNuoi","/Service/BangGia","/Service/TongQuat","/Service/TamSoatUngThu",
                "/News","/Contact","/Account/Register","/Account/Login","/Admin/Account/Login")) {
            mvc.perform(get(route)).andExpect(status().isOk());
        }
        mvc.perform(post("/AiChat/SendMessage").with(csrf()).contentType("application/json").content("{\"message\":\"đặt lịch\"}"))
                .andExpect(jsonPath("$.success").value(true)).andExpect(jsonPath("$.reply").isNotEmpty());
    }

    @Test void chatQuickRepliesUseTodaysRosterAndClinicalFee() throws Exception {
        int dept = db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,sample);
        for (int days : List.of(0,1)) {
            int doctor = db.queryForObject("INSERT dbo.Employees(DeptID, FullName, JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",
                    Integer.class,dept,sample+"-day"+days);
            db.update("INSERT dbo.DoctorSchedules(DoctorID,WorkDate,ShiftType,IsAvailable) VALUES(?,DATEADD(day,?,CAST(GETDATE() AS date)),N'Sáng',0)",doctor,days);
        }
        String path = "/AiChat/SendMessage";
        mvc.perform(post(path).with(csrf()).contentType("application/json").content("{\"message\":\"Hôm nay có những bác sĩ nào trực khám?\"}"))
                .andExpect(jsonPath("$.reply",containsString(sample+"-day0")))
                .andExpect(jsonPath("$.reply",containsString("Đã kín lịch")))
                .andExpect(jsonPath("$.reply",org.hamcrest.Matchers.not(containsString(sample+"-day1"))));
        mvc.perform(post(path).with(csrf()).contentType("application/json").content("{\"message\":\"Chi phí khám lâm sàng tại phòng khám là bao nhiêu?\"}"))
                .andExpect(jsonPath("$.reply",containsString("150.000 đồng")));
    }

    @Test void submittedContactAndPublishedArticle() throws Exception {
        mvc.perform(post("/Contact/Index").with(csrf()).param("FullName","Mẫu").param("Email","test@example.org")
                        .param("Subject",sample).param("MessageContent","Kiểm thử")).andExpect(status().is3xxRedirection());
        assertThat(db.queryForObject("SELECT Status FROM dbo.Contacts WHERE Subject=?",String.class,sample)).isEqualTo("New");
        int contact=db.queryForObject("SELECT ContactID FROM dbo.Contacts WHERE Subject=?",Integer.class,sample);
        var admin=authentication(UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(1,1,null,sample,Workspace.ADMIN),
                null,AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
        mvc.perform(get("/Admin/Home/Index").with(admin)).andExpect(status().isOk())
                    .andExpect(content().string(org.hamcrest.Matchers.startsWith("<!DOCTYPE html>"))).andExpect(content().string(containsString("appointmentChart")));
        for(String range:List.of("this_month","this_year","custom_month","all_time")) {
            mvc.perform(get("/Admin/FinancialReport").with(admin).param("timeRange",range).param("month","2").param("year","2024"))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Biểu đồ dòng tiền")));
        }
        int type=db.queryForObject("INSERT dbo.DeptTypes(DeptTypeName) OUTPUT inserted.DeptTypeID VALUES(?)",Integer.class,sample);
        mvc.perform(get("/Admin/Department/Create").with(admin)).andExpect(status().isOk());
        mvc.perform(post("/Admin/Department/Create").with(admin).with(csrf()).param("DeptName",sample).param("DeptTypeID",""+type).param("Location","Tầng 2"))
                .andExpect(redirectedUrl("/Admin/Department/Index"));
        int department=db.queryForObject("SELECT DeptID FROM dbo.Departments WHERE DeptName=?",Integer.class,sample);
        mvc.perform(get("/Admin/Department/Index").with(admin).param("searchString",sample)).andExpect(status().isOk()).andExpect(content().string(containsString(sample)));
        for(String action:List.of("Edit","Details","Delete")) mvc.perform(get("/Admin/Department/"+action+"/"+department).with(admin)).andExpect(status().isOk()).andExpect(content().string(containsString(sample)));
        mvc.perform(get("/Admin/Contact").with(admin).param("searchString",sample)).andExpect(status().isOk()).andExpect(content().string(containsString(sample)));
        mvc.perform(get("/Admin/Contact/Details/"+contact).with(admin)).andExpect(status().isOk()).andExpect(content().string(containsString("Kiểm thử")));
        mvc.perform(post("/Admin/Contact/Resolve").with(admin).with(csrf()).param("ContactId",""+contact).param("Status","DaXuLy").param("ResolveNote","Hoàn tất")).andExpect(redirectedUrl("/Admin/Contact/Details/"+contact));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Contacts WHERE ContactID=? AND Status='DaXuLy' AND ResolvedDate IS NOT NULL",Integer.class,contact)).isOne();
        mvc.perform(get("/Admin/Contact/Delete/"+contact).with(admin)).andExpect(status().isOk());
        mvc.perform(post("/Admin/Contact/Delete").with(admin).with(csrf()).param("id",""+contact)).andExpect(redirectedUrl("/Admin/Contact/Index"));
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,sample);
        int author=db.queryForObject("INSERT dbo.Employees(DeptID, FullName, JobTitle) OUTPUT inserted.EmpID VALUES(?,?, N'Biên tập viên')",Integer.class,dept,sample);
        db.update("INSERT dbo.Articles(Title,Slug,Content,Category,AuthorID,Status) VALUES(?,?,?,N'Tin tức',?,'Published')",sample,sample,"<p>Bài viết thử</p>",author);
        db.update("UPDATE dbo.Articles SET ThumbnailUrl='/news/missing-test-image.jpg' WHERE Slug=?",sample);
        mvc.perform(get("/news/missing-test-image.jpg")).andExpect(status().isNotFound());
        mvc.perform(get("/News").param("search",sample)).andExpect(status().isOk()).andExpect(content().string(containsString(sample)));
        mvc.perform(get("/tin-tuc/"+sample)).andExpect(status().isOk()).andExpect(content().string(containsString("<p>Bài viết thử</p>")))
                .andExpect(content().string(containsString("article-hero-placeholder")))
                .andExpect(content().string(containsString("this.nextElementSibling.hidden=false")));
        assertThat(db.queryForObject("SELECT ViewCount FROM dbo.Articles WHERE Slug=?",Integer.class,sample)).isOne();
    }

    @Test void newsCombinesPublishedCategoriesWithSearchAndKeepsPageContext() throws Exception {
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,sample);
        int author=db.queryForObject("INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Biên tập viên')",Integer.class,dept,sample);
        String category = "Cẩm nang & tin " + sample;
        for (int i=0; i<14; i++) {
            db.update("""
                    INSERT dbo.Articles(Title,Slug,Content,Category,AuthorID,Status,PublishDate)
                    VALUES(?,?,N'<p>Nội dung...</p>',?,?,?,'2026-04-24')
                    """, (i==11?"Khác":sample)+" "+i,sample+"-"+i,
                    i==12 ? sample+" khác" : i==13 ? sample+" nháp" : category,author,i==13?"Draft":"Published");
        }
        var result=mvc.perform(get("/News/Index").param("category",category).param("search"," "+sample+" ").param("page","9"))
                .andExpect(status().isOk()).andExpect(model().attribute("page",2))
                .andExpect(model().attribute("first",11)).andExpect(model().attribute("last",11))
                .andExpect(model().attribute("total",11)).andExpect(model().attributeDoesNotExist("lead"))
                .andReturn();
        var page=org.jsoup.Jsoup.parse(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        assertThat(page.select(".filter-tab.active").text()).isEqualTo(category);
        assertThat(page.select(".filter-tab").eachText()).contains(sample+" khác").doesNotContain(sample+" nháp");
        assertThat(page.select(".filter-tab").eachAttr("href")).allMatch(url -> url.contains("search="+sample));
        assertThat(page.select("form.filter-search input[name=category]").val()).isEqualTo(category);
        assertThat(page.select(".article-card")).hasSize(1);
        assertThat(page.select(".article-meta-small").text()).contains("24/04/2026");
        assertThat(page.select(".pagination-info").text()).contains("11–11");
        String href=page.select(".news-card-link").attr("href");
        assertThat(href).contains("/tin-tuc/"+sample+"-10","search="+sample,"page=2");
        var detail=mvc.perform(get(java.net.URI.create(href))).andExpect(status().isOk())
                .andExpect(model().attribute("pending",true)).andReturn();
        var article=org.jsoup.Jsoup.parse(detail.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        assertThat(article.select(".article-detail-body").text()).contains("đang được cập nhật").doesNotContain("Nội dung...");
        assertThat(article.select(".meta-stats-detail").text()).doesNotContain("phút đọc");
        String back=article.select(".btn-back-articles").attr("href");
        mvc.perform(get(java.net.URI.create(back))).andExpect(status().isOk())
                .andExpect(model().attribute("category",category)).andExpect(model().attribute("page",2))
                .andExpect(model().attribute("search",sample));
        mvc.perform(get("/News").param("search",sample+"-absent")).andExpect(status().isOk())
                .andExpect(model().attribute("total",0)).andExpect(content().string(containsString("Không tìm thấy bài viết")));
    }

    @Test void invalidRegistrationPreservesContactFieldsAndShowsEachError() throws Exception {
        String path = "/Account/Register";
        mvc.perform(post(path).with(csrf()).param("FullName",sample).param("PhoneNumber","bad-phone")
                .param("Password","xy12").param("ConfirmPassword","private-confirmation"))
                .andExpect(status().isOk()).andExpect(view().name("Account/Register"))
                .andExpect(content().string(containsString(sample)))
                .andExpect(content().string(containsString("bad-phone")))
                .andExpect(content().string(containsString("Số điện thoại không hợp lệ")))
                .andExpect(content().string(containsString("Mật khẩu xác nhận không khớp")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("private-confirmation"))));
        mvc.perform(post(path).with(csrf())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Vui lòng nhập họ tên")));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.PatientAccounts WHERE PhoneNumber='bad-phone'",Integer.class)).isZero();
    }

    @Test void profileIdentifiersAreUniqueAndDisplayedOnlyForTheRightPatient() throws Exception {
        int owner=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'20000101',1)",Integer.class,sample);
        db.update("INSERT dbo.Patients(FullName,DOB,Gender,CitizenID,BHYT_Code) VALUES(?,'19800101',0,?,?)","Khác","C"+sample,"B"+sample);
        var session=authentication(UsernamePasswordAuthenticationToken.authenticated(
                new HospitalPrincipal(1,null,owner,sample,Workspace.PATIENT),null,AuthorityUtils.createAuthorityList("ROLE_PATIENT")));
        String path="/Profile/Edit";
        mvc.perform(get(path).with(session)).andExpect(content().string(containsString("name=\"CitizenId\"")))
            .andExpect(content().string(containsString("name=\"BhytCode\"")));
        for (String key : List.of("CitizenId","BhytCode")) {
            mvc.perform(post(path).with(csrf()).with(session).param("FullName",sample).param("Dob","2000-01-01")
                .param("Gender","true").param(key,key.substring(0,1)+sample).param("WorkplaceOrSchool","Thử lại"))
                .andExpect(model().attributeExists("error")).andExpect(content().string(containsString("Thử lại")));
        }
        assertThat(db.queryForObject("SELECT WorkplaceOrSchool FROM dbo.Patients WHERE PatientID=?",String.class,owner)).isNull();
        mvc.perform(post(path).with(csrf()).with(session).param("FullName",sample).param("Dob","2000-01-01")
            .param("Gender","true").param("CitizenId"," 012345678901 ").param("BhytCode","GD"+sample)
            .param("WorkplaceOrSchool","Đại học Vinh")).andExpect(redirectedUrl("/Profile/Index"));
        em.flush();em.clear();
        mvc.perform(get("/Profile/Index").with(session)).andExpect(content().string(containsString("012345678901")))
            .andExpect(content().string(containsString("GD"+sample))).andExpect(content().string(containsString("Đại học Vinh")));
    }

    @Test void sharingPhoneNeverSelectsARelativeImplicitly() throws Exception {
        int owner=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",Integer.class,sample);
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,sample);
        int doctor=db.queryForObject("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",Integer.class,sample,dept);
        String phone="0900000000";
        int first=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender,Phone,CreatedByPatientId,CitizenID) OUTPUT inserted.PatientID VALUES(?,'20100101',1,?,?,?)",Integer.class,sample,phone,owner,sample);
        var session=authentication(UsernamePasswordAuthenticationToken.authenticated(
                new HospitalPrincipal(1,null,owner,sample,Workspace.PATIENT),null,AuthorityUtils.createAuthorityList("ROLE_PATIENT")));
        java.util.function.Function<String,org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder> form =
                slot -> post("/Booking/Index").with(csrf()).with(session).param("BookingType","relative")
                .param("AppDate",LocalDate.now().plusDays(2).toString()).param("TimeSlot",slot).param("DoctorId",""+doctor)
                .param("Patient.FullName","Người thứ hai").param("Patient.Phone",phone).param("Patient.Gender","false")
                .param("Patient.Dob","2012-02-02");
        mvc.perform(form.apply("08:00")).andExpect(redirectedUrl("/Booking/Index"));
        int second=db.queryForObject("SELECT PatientID FROM dbo.Patients WHERE CreatedByPatientId=? AND PatientID<>?",Integer.class,owner,first);
        mvc.perform(form.apply("08:00")).andExpect(model().attributeExists("formError"));
        mvc.perform(form.apply("08:00").param("SelectedRelativeId",""+second).param("Patient.Email","duplicate@example.org"))
            .andExpect(model().attribute("formError",containsString("đã có lịch")));
        assertThat(db.queryForObject("SELECT Email FROM dbo.Patients WHERE PatientID=?",String.class,second)).isNull();
        mvc.perform(form.apply("09:00").param("SelectedRelativeId",""+second).param("Patient.Email","second@example.org"))
            .andExpect(redirectedUrl("/Booking/Index"));
        assertThat(db.queryForObject("SELECT Email FROM dbo.Patients WHERE PatientID=?",String.class,second)).isEqualTo("second@example.org");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Appointments WHERE PatientID=?",Integer.class,second)).isEqualTo(2);
        assertThat(db.queryForMap("SELECT FullName,CitizenID FROM dbo.Patients WHERE PatientID=?",first))
            .containsEntry("FullName",sample).containsEntry("CitizenID",sample);
    }

    @Test void receptionSubmissionRestoresOnlyIntakeFieldsOnError() throws Exception {
        var staff=authentication(UsernamePasswordAuthenticationToken.authenticated(
                new HospitalPrincipal(2,1,null,"Lễ tân",Workspace.RECEPTION),null,AuthorityUtils.createAuthorityList("ROLE_RECEPTION")));
        var result=mvc.perform(post("/Admin/ReceptionWorkspace/WalkIn").with(csrf()).with(staff)
                .param("DoctorId","-1").param("FullName","Khách thử").param("PhoneNumber","0900000000")
                .param("DateOfBirth","2000-02-01").param("Email","retry@example.org")
                .param("Reason","Thử <lại>").param("Ignore","private-test-value"))
            .andExpect(flash().attributeExists("error","intakeDraft")).andReturn();
        mvc.perform(get("/Admin/ReceptionWorkspace/Index").with(staff).flashAttrs(result.getFlashMap()))
            .andExpect(content().string(containsString("retry@example.org")))
            .andExpect(content().string(containsString("Thử &lt;lại&gt;")))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("private-test-value"))));
    }

    @Test void selfBookingSavesOnlyOwnDetailsAndKeepsExistingValues() throws Exception {
        int patient = db.queryForObject("INSERT dbo.Patients(FullName,Phone,DOB,Gender) OUTPUT inserted.PatientID VALUES(?, '0900000001', '20000101', 0)",Integer.class,sample);
        int other = db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender,CitizenID) OUTPUT inserted.PatientID VALUES(?, '20010101', 1, ?)",Integer.class,"Khác",sample);
        int clinical = db.queryForObject("INSERT dbo.DeptTypes(DeptTypeName) OUTPUT inserted.DeptTypeID VALUES(N'Lâm sàng')",Integer.class);
        int dept = db.queryForObject("INSERT dbo.Departments(DeptName,DeptTypeID) OUTPUT inserted.DeptID VALUES(?,?)",Integer.class,sample,clinical);
        int doctor = db.queryForObject("INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",Integer.class,dept,sample);
        var session = authentication(UsernamePasswordAuthenticationToken.authenticated(
            new HospitalPrincipal(1,null,patient,sample,Workspace.PATIENT), null,AuthorityUtils.createAuthorityList("ROLE_PATIENT")));
        var date = LocalDate.now().plusDays(2).toString();
        var path = "/Booking/Index";
        mvc.perform(post(path).with(session).with(csrf()).param("BookingType","self")
                .param("AppDate",date).param("TimeSlot","08:00").param("DoctorId",""+doctor)
                .param("Patient.Email","draft@example.org").param("Patient.CitizenId",sample))
            .andExpect(status().isOk()).andExpect(model().attributeExists("formError"))
            .andExpect(content().string(containsString("data-submitted=\"draft@example.org\"")));
        assertThat(db.queryForObject("SELECT Email FROM dbo.Patients WHERE PatientID=?",String.class,patient)).isNull();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Appointments WHERE PatientID=?",Integer.class,patient)).isZero();

        mvc.perform(post(path).with(session).with(csrf()).param("BookingType","self")
                .param("AppDate",date).param("TimeSlot","08:00").param("DoctorId",""+doctor)
                .param("SelectedRelativeId",""+other).param("Patient.PatientID",""+other)
                .param("Patient.Phone","0900000002").param("Patient.FullName","Khác")
                .param("Patient.Email"," self@example.org ").param("Patient.CitizenId","012345678901")
                .param("Patient.BhytCode","GD1234567890123").param("Patient.Address","Vinh")
                .param("Patient.Occupation","Sinh viên").param("Patient.WorkplaceOrSchool","Đại học Vinh")
                .param("Patient.Dob","1999-05-02").param("Patient.Gender","true"))
            .andExpect(redirectedUrl(path));
        mvc.perform(post(path).with(session).with(csrf()).param("BookingType","self")
                .param("AppDate",date).param("TimeSlot","09:00").param("DoctorId",""+doctor)
                .param("Patient.Email","  ").param("Patient.Address","Địa chỉ mới"))
            .andExpect(redirectedUrl(path));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Appointments WHERE PatientID=?",Integer.class,patient)).isEqualTo(2);
        assertThat(db.queryForObject("SELECT Email FROM dbo.Patients WHERE PatientID=?",String.class,other)).isNull();
        var profile = db.queryForMap("SELECT *,CONVERT(char(10),DOB,23) birth FROM dbo.Patients WHERE PatientID=?",patient);
        assertThat(profile).containsEntry("FullName",sample).containsEntry("Phone","0900000001")
            .containsEntry("Email","self@example.org").containsEntry("CitizenID","012345678901")
            .containsEntry("BHYT_Code","GD1234567890123").containsEntry("Address","Địa chỉ mới")
            .containsEntry("Occupation","Sinh viên").containsEntry("WorkplaceOrSchool","Đại học Vinh")
            .containsEntry("birth","1999-05-02").containsEntry("Gender",true);
        mvc.perform(get("/Booking").with(session)).andExpect(content().string(containsString("value=\"self@example.org\"")));
    }

    @Test void registerBookAndReceiveScopedNotification() throws Exception {
        String phone="08"+String.format("%08d",Integer.toUnsignedLong(sample.hashCode())%100000000);
        mvc.perform(post("/Account/Register").with(csrf()).param("FullName",sample).param("PhoneNumber",phone)
                .param("Dob","1995-01-01").param("Gender","true")
                .param("Password",sample).param("ConfirmPassword",sample)).andExpect(redirectedUrl("/Account/Login"));
        int patient=db.queryForObject("SELECT PatientId FROM dbo.PatientAccounts WHERE PhoneNumber=?",Integer.class,phone);
        int clinical=db.queryForObject("INSERT dbo.DeptTypes(DeptTypeName) OUTPUT inserted.DeptTypeID VALUES(N'Lâm sàng')",Integer.class);
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName,DeptTypeID) OUTPUT inserted.DeptID VALUES(?,?)",Integer.class,sample,clinical);
        int doctor=db.queryForObject("INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",Integer.class,dept,sample);
        var principal=new HospitalPrincipal(1,null,patient,sample,Workspace.PATIENT);
        var session=authentication(UsernamePasswordAuthenticationToken.authenticated(principal,null,AuthorityUtils.createAuthorityList("ROLE_PATIENT")));
        String departmentLink="/Booking/Index?khoa="+dept;
        for (String route : List.of("/Specialty", "/Specialty/Details?id="+dept)) {
            mvc.perform(get(route)).andExpect(status().isOk()).andExpect(content().string(containsString(departmentLink)));
        }
        mvc.perform(get(departmentLink).with(session)).andExpect(status().isOk())
                .andExpect(model().attribute("selectedDept",dept));

        String bookingLink="/Booking/Index?doctorId="+doctor;
        for (String route : List.of("/Doctor", "/Doctor/Details?id="+doctor, "/Specialty/Details?id="+dept)) {
            mvc.perform(get(route)).andExpect(status().isOk()).andExpect(content().string(containsString(bookingLink)));
        }
        mvc.perform(get(bookingLink).with(session)).andExpect(status().isOk())
                .andExpect(model().attribute("selectedDoctor",doctor)).andExpect(model().attribute("selectedDept",dept));
        mvc.perform(get("/Booking")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/Booking").with(session)).andExpect(status().isOk()).andExpect(content().string(containsString(phone)));
        mvc.perform(post("/Booking/Index").with(session).with(csrf()).param("BookingType","relative")
                .param("DoctorId",""+doctor).param("AppDate",LocalDate.now().minusDays(1).toString())
                .param("TimeSlot","08:00").param("Reason","Lịch tái khám").param("Patient.FullName","Người thân mẫu"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("formError"))
                .andExpect(content().string(containsString("data-restore=\"relative\"")))
                .andExpect(content().string(containsString("data-submitted=\"Người thân mẫu\"")))
                .andExpect(content().string(containsString(">Lịch tái khám</textarea>")));
        mvc.perform(post("/Booking/Index").with(session).with(csrf()).param("BookingType","self")
                .param("AppDate",LocalDate.now().plusDays(2).toString()).param("TimeSlot","08:00").param("DoctorId",""+doctor))
                .andExpect(redirectedUrl("/Booking/Index"));
        assertThat(db.queryForObject("SELECT Status FROM dbo.Appointments WHERE PatientID=?",String.class,patient)).isEqualTo("ChoXacNhan");
        db.update("UPDATE dbo.Appointments SET Status='Confirmed' WHERE PatientID=?",patient);
        mvc.perform(get("/Profile/GetNotifications").with(session)).andExpect(jsonPath("$.data[0].patientId").value(patient));
        mvc.perform(get("/Profile/Index").with(session)).andExpect(status().isOk()).andExpect(content().string(containsString("Đã xác nhận (Đến thẳng phòng khám)")));
        int relative=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender,CreatedByPatientId) OUTPUT inserted.PatientID VALUES(?, '20010101', 1, ?)",Integer.class,"Người thân thử",patient);
        mvc.perform(get("/Booking").with(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-dob=\"2001-01-01\"")))
                .andExpect(content().string(containsString("data-gender=\"true\"")));
        int outsider=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?, '20010101', 1)",Integer.class,"Người khác");
        int record=db.queryForObject("INSERT dbo.MedicalRecords(PatientID,DoctorID,Conclusion) OUTPUT inserted.RecordID VALUES(?,?,?)",Integer.class,relative,doctor,"Kết luận thử");
        int outsideRecord=db.queryForObject("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)",Integer.class,outsider,doctor);
        db.update("INSERT dbo.Prescriptions(RecordID,DoctorID,Note,Status) VALUES(?,?,?,'Dispensed')",record,doctor,"Ghi chú thử");
        int service=db.queryForObject("INSERT dbo.MedicalServices(ServiceName,BasePrice) OUTPUT inserted.ServiceID VALUES(?,123)",Integer.class,sample);
        db.update("INSERT dbo.RecordServices(RecordID,ServiceID,DoctorID,ResultValue,ResultImages) VALUES(?,?,?,?,?)",record,service,doctor,"Kết quả thử","/test-image.png");
        mvc.perform(get("/Profile/MedicalHistory").param("patientId",""+relative).with(session)).andExpect(status().isOk()).andExpect(content().string(containsString("Chi tiết")));
        mvc.perform(get("/Profile/RecordDetails/"+record).with(session)).andExpect(content().string(containsString("Đã cấp phát thuốc"))).andExpect(status().isOk()).andExpect(content().string(containsString("Ghi chú thử"))).andExpect(content().string(containsString("Kết quả thử")));
        mvc.perform(get("/Profile/RecordDetails/"+outsideRecord).with(session)).andExpect(status().isForbidden());
        mvc.perform(get("/Profile/Index").param("patientId",""+outsider).with(session)).andExpect(status().isForbidden());
        mvc.perform(get("/Profile/Edit").with(session)).andExpect(status().isOk());
        mvc.perform(post("/Profile/Edit").with(session).with(csrf()).param("FullName","Tên cập nhật").param("Dob","1995-01-01").param("Gender","true").param("PatientID",""+outsider)).andExpect(redirectedUrl("/Profile/Index"));
        em.flush();
        assertThat(db.queryForObject("SELECT FullName FROM dbo.Patients WHERE PatientID=?",String.class,patient)).isEqualTo("Tên cập nhật");
        mvc.perform(get("/Doctor/Details").param("id",""+doctor)).andExpect(status().isOk());
        mvc.perform(get("/Specialty/Details").param("id",""+dept)).andExpect(status().isOk());
        var reception=authentication(UsernamePasswordAuthenticationToken.authenticated(
                new HospitalPrincipal(2,doctor,null,"Lễ tân",Workspace.RECEPTION),null,AuthorityUtils.createAuthorityList("ROLE_RECEPTION")));
        db.update("INSERT dbo.DoctorSchedules(DoctorID,WorkDate,ShiftType,IsAvailable) VALUES(?,CAST(GETDATE() AS date),N'Sáng',1)",doctor);
        int app=db.queryForObject("SELECT AppID FROM dbo.Appointments WHERE PatientID=?",Integer.class,patient);
        db.update("UPDATE dbo.Appointments SET Status='Pending' WHERE AppID=?",app);
        mvc.perform(get("/Admin/ReceptionWorkspace/Index").with(reception)).andExpect(status().isOk()).andExpect(content().string(containsString(phone)));
        mvc.perform(post("/Admin/ReceptionWorkspace/UpdateStatus").with(reception).with(csrf()).param("id",""+app).param("status","Confirmed")).andExpect(status().is3xxRedirection());
        var checkIn = post("/Admin/ReceptionWorkspace/CheckIn").with(reception).with(csrf())
                .param("appointmentId",""+app).param("doctorId",""+doctor);
        // The online booking is two days ahead. Only accept it on the appointment date.
        mvc.perform(checkIn).andExpect(flash().attributeExists("error"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE AppointmentID=?",Integer.class,app)).isZero();
        db.update("UPDATE dbo.Appointments SET AppDate=CONVERT(date,GETDATE()) WHERE AppID=?",app);
        mvc.perform(checkIn).andExpect(flash().attributeExists("success"));
        mvc.perform(checkIn).andExpect(flash().attributeExists("error"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE AppointmentID=?",Integer.class,app)).isOne();
        mvc.perform(post("/Admin/ReceptionWorkspace/WalkIn").with(reception).with(csrf())
                .param("DateOfBirth","2010-02-01").param("FullName","Hồ sơ khác").param("Gender","Nữ")
                .param("DoctorId",""+doctor).param("PhoneNumber",phone))
                .andExpect(flash().attributeExists("error","intakeDraft"));
        assertThat(db.queryForObject("SELECT FullName FROM dbo.Patients WHERE PatientID=?",String.class,patient)).isEqualTo("Tên cập nhật");
        mvc.perform(post("/Admin/ReceptionWorkspace/WalkIn").with(reception).with(csrf()).param("DateOfBirth","1995-01-01").param("FullName","Tên cập nhật")
                .param("Gender","Nam").param("DoctorId",""+doctor).param("PhoneNumber",phone).param("Reason","Lý do thử")).andExpect(status().is3xxRedirection());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE AppointmentID IS NULL AND PatientID=? AND Notes=N'Lý do thử'",Integer.class,patient)).isOne();
        mvc.perform(get("/Admin/ReceptionWorkspace/Index").with(reception)).andExpect(content().string(containsString("Lý do thử")));
        var lab=authentication(UsernamePasswordAuthenticationToken.authenticated(
                new HospitalPrincipal(3,doctor,null,"Kỹ thuật viên",Workspace.LAB),null,AuthorityUtils.createAuthorityList("ROLE_LAB")));
        int rs=db.queryForObject("SELECT RS_ID FROM dbo.RecordServices WHERE RecordID=?",Integer.class,record);
        db.update("UPDATE dbo.RecordServices SET Status='ChoThucHien' WHERE RS_ID=?",rs);
        mvc.perform(get("/Admin/LabWorkspace/Index").with(lab)).andExpect(status().isOk()).andExpect(content().string(containsString(sample)));
        mvc.perform(post("/Admin/LabWorkspace/AcceptRequest").with(lab).with(csrf()).param("rsId",""+rs)).andExpect(flash().attributeExists("error"));
        db.update("UPDATE dbo.MedicalRecords SET IsEmergency=1 WHERE RecordID=?",record);
        mvc.perform(post("/Admin/LabWorkspace/AcceptRequest").with(lab).with(csrf()).param("rsId",""+rs)).andExpect(flash().attributeExists("success"));
        mvc.perform(get("/Admin/LabWorkspace/Index").with(lab)).andExpect(status().isOk());
        mvc.perform(post("/Admin/LabWorkspace/SubmitResult").with(lab).with(csrf()).param("rsId",""+rs).param("resultValue","Xét nghiệm thử").param("resultImages","/assets/result.png?frames=1,2, /assets/scan.jpg")).andExpect(flash().attributeExists("success"));
        mvc.perform(get("/Admin/LabWorkspace/PrintResult/"+rs).with(lab)).andExpect(content().string(containsString("Xét nghiệm thử")))
                .andExpect(content().string(containsString("href=\"/assets/result.png?frames=1,2\"")))
                .andExpect(content().string(containsString("href=\"/assets/scan.jpg\"")));
        mvc.perform(get("/Admin/LabWorkspace/Index").with(lab)).andExpect(content().string(containsString("/Admin/LabWorkspace/PrintResult/"+rs)));
    }
}
