package com.benhvien.htttbenhvien;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@TestPropertySource("classpath:hospital-test.properties")
@AutoConfigureMockMvc
@Transactional
class WorkspaceLoginTests {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    private final String login = UUID.randomUUID().toString().substring(0, 14);
    private final String password = UUID.randomUUID().toString();

    @BeforeEach
    void requireTestDatabase() {
        assertThat(jdbc.queryForObject("SELECT DB_NAME()", String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
    }

    private void staff(String role, String stored, boolean active) {
        int dept = jdbc.queryForObject("INSERT dbo.Departments (DeptName) OUTPUT inserted.DeptID VALUES (?)",
                Integer.class, "Test");
        int emp = jdbc.queryForObject("""
                INSERT dbo.Employees (DeptID, FullName, JobTitle) OUTPUT inserted.EmpID VALUES (?, ?, ?)
                """, Integer.class, dept, "Nhân viên kiểm thử", "Test");
        jdbc.update("INSERT dbo.Accounts (EmpID, Username, Password, RoleName, IsActive) VALUES (?, ?, ?, ?, ?)",
                emp, login, stored, role, active);
    }

    private int patient(String stored, boolean active) {
        int id = jdbc.queryForObject("""
                INSERT dbo.Patients (FullName, DOB, Gender) OUTPUT inserted.PatientID VALUES (?, '20000101', 0)
                """, Integer.class, "Bệnh nhân kiểm thử");
        jdbc.update("INSERT dbo.PatientAccounts (PatientId, PhoneNumber, Password, IsActive) VALUES (?, ?, ?, ?)",
                id, login, stored, active);
        return id;
    }

    private static String digest(String value) throws Exception {
        return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    @ParameterizedTest
    @CsvSource({"Admin,ADMIN", "Bác sĩ,DOCTOR", "Nurse,NURSE", "LeTan,RECEPTION",
            "CanLamSang,LAB", "Dược sĩ,PHARMACY", "ThuNgan,CASHIER", "KeToan,ACCOUNTING", "Emergency,EMERGENCY"})
    void staffCanOpenOnlyAssignedSpaces(String storedRole, Workspace role) throws Exception {
        staff(storedRole, digest(password + "HTTTBenhVien_Salt_2024"), true);
        String landingUrl=role==Workspace.EMERGENCY?"/Admin/Home/Index":role.landingPage();
        var result = mvc.perform(post("/Admin/Account/Login").with(csrf())
                        .param("username", login).param("password", password))
                .andExpect(redirectedUrl(landingUrl)).andExpect(cookie().doesNotExist("JSESSIONID")).andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session.getMaxInactiveInterval()).isEqualTo(8 * 3600);
        var landing=mvc.perform(get(landingUrl).session(session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        var menu=org.jsoup.Jsoup.parse(landing).select("a.nav-link[href^='/Admin/'],a.dropdown-item[href^='/Admin/']");
        var links=new java.util.LinkedHashSet<>(menu.eachAttr("href"));
        if (landingUrl.equals("/Admin/Home/Index")) {
            var quick=org.jsoup.Jsoup.parse(landing).select("a.quick-action-btn").eachAttr("href");
            if(role==Workspace.EMERGENCY) assertThat(quick).containsExactly("/Admin/EmergencyWorkspace/Index");
            if(role==Workspace.NURSE) assertThat(quick).containsExactlyInAnyOrder("/Admin/Patient/Create","/Admin/Appointment/Create");
            links.addAll(quick);
        }
        assertThat(links).as("Menu for %s",role).contains("/Admin/Account/Profile");
        for(String link:links) {
            var response=mvc.perform(get(link).session(session)).andReturn();
            assertThat(response.getResponse().getStatus()).as("%s opening %s",role,link).isEqualTo(200);
            assertThat(response.getModelAndView()).isNotNull();
            assertThat(response.getModelAndView().getViewName()).startsWith("Areas/Admin/");
        }
        for (Workspace target : Workspace.values()) {
            boolean sharedCashDesk = role == Workspace.ACCOUNTING && target == Workspace.CASHIER;
            boolean allowed = target == role || sharedCashDesk || (role == Workspace.ADMIN && target != Workspace.PATIENT);
            var visit=mvc.perform(get(target.getPath()).session(session));
            if(allowed) visit.andExpect(redirectedUrl(target.landingPage()));
            else visit.andExpect(status().isForbidden());
        }
    }

    @Test
    void originalAccessDeniedAddressRendersWithoutLogin() throws Exception {
        mvc.perform(get("/Admin/Account/AccessDenied")).andExpect(status().isForbidden())
                .andExpect(view().name("error/403"));
    }

    @Test
    void patientAndStaffWithSameLoginStaySeparate() throws Exception {
        staff("Admin", new BCryptPasswordEncoder().encode("employee-only"), true);
        int id = patient(digest(password), true);
        rejects("staff", password);
        rejects("patient", "employee-only");
        rejects("patient", digest(password));
        var result = mvc.perform(post("/login").with(csrf()).param("portal", "patient").param("username", login)
                        .param("password", password).param("remember", "on"))
                .andExpect(redirectedUrl("/Home/Index"))
                .andExpect(cookie().maxAge("JSESSIONID", 7 * 86400)).andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        var context = (SecurityContext) session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        var principal = (HospitalPrincipal) context.getAuthentication().getPrincipal();
        assertThat(principal.patientId()).isEqualTo(id);
        assertThat(principal.employeeId()).isNull();
        assertThat(context.getAuthentication().getCredentials()).isNull();
        for (Workspace space : Workspace.values()) {
            var response=mvc.perform(get(space.getPath()).session(session));
            if(space==Workspace.PATIENT) response.andExpect(redirectedUrl("/Profile/Index"));
            else response.andExpect(status().isForbidden());
        }
        mvc.perform(post("/logout").session(session)).andExpect(status().isForbidden());
        mvc.perform(post("/logout").session(session).with(csrf())).andExpect(redirectedUrl("/login?logout"));
        assertThat(session.isInvalid()).isTrue();
        mvc.perform(post("/login").with(csrf()).param("portal", "staff").param("username", login)
                .param("password", "employee-only")).andExpect(redirectedUrl(Workspace.ADMIN.getPath()));
    }

    @Test
    void storedRoleAndAccountStatusControlLogin() throws Exception {
        staff("Patient", password, true);
        patient(password, false);
        rejects("staff", password);
        rejects("patient", password);
        jdbc.update("UPDATE dbo.Accounts SET RoleName = 'Doctor', IsActive = 0 WHERE Username = ?", login);
        rejects("staff", password);
        jdbc.update("UPDATE dbo.Accounts SET IsActive = 1 WHERE Username = ?", login);
        mvc.perform(post("/login").with(csrf()).param("portal", "staff").param("username", login)
                .param("password", password)).andExpect(redirectedUrl(Workspace.DOCTOR.getPath()));
        staff("Admin", password, true);
        rejects("staff", password);
    }

    @Test
    void anonymousRequestsAndLoginForms() throws Exception {
        mvc.perform(get("/workspace/bac-si")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/login").param("portal", "patient")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Số điện thoại")));
        mvc.perform(post("/login").param("portal", "patient")).andExpect(status().isForbidden());
    }

    @Test
    void patientLoginRestoresDoctorFromSavedBookingRequest() throws Exception {
        patient(digest(password), true);
        var visit = mvc.perform(get("/Booking/Index?doctorId=14"))
                .andExpect(redirectedUrl("/Account/Login")).andReturn();
        var session = (MockHttpSession) visit.getRequest().getSession(false);
        var response = mvc.perform(post("/Account/Login").session(session).with(csrf())
                        .param("PhoneNumber", login).param("Password", password).param("returnUrl", ""))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse();
        var target = org.springframework.web.util.UriComponentsBuilder.fromUriString(response.getRedirectedUrl()).build();
        assertThat(target.getPath()).isEqualTo("/Booking/Index");
        assertThat(target.getQueryParams().getFirst("doctorId")).isEqualTo("14");
    }

    @Test
    void originalPatientFormRemembersSessionAndReturnsToBooking() throws Exception {
        patient(digest(password), true);
        String target = "/Booking/Index?doctorId=2";
        String route = "/Account/Login";
        mvc.perform(get(route).param("returnUrl",target)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(target)));
        var result = mvc.perform(post(route).with(csrf()).param("PhoneNumber",login).param("Password",password)
                        .param("RememberMe","true").param("returnUrl",target))
                .andExpect(redirectedUrl(target)).andExpect(cookie().maxAge("JSESSIONID",7*86400)).andReturn();
        var session = (MockHttpSession)result.getRequest().getSession(false);
        mvc.perform(post("/Account/Logout").session(session).with(csrf())).andExpect(redirectedUrl("/Home/Index"));
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void staffPortalRestoresAdminPageAndRejectsWrongPortalCredentials() throws Exception {
        staff("Admin", digest(password), true);
        mvc.perform(post("/Account/Login").with(csrf()).param("PhoneNumber",login)
                .param("Password",password).param("portal","staff")).andExpect(redirectedUrl("/Account/Login?error"));
        String target = "/Admin/Account/Profile";
        var visit = mvc.perform(get(target)).andExpect(redirectedUrl("/Admin/Account/Login")).andReturn();
        var session = (MockHttpSession)visit.getRequest().getSession(false);
        mvc.perform(post("/Admin/Account/Login").session(session).with(csrf()).param("username",login)
                .param("password",password)).andExpect(status().is3xxRedirection())
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl()).matches("/Admin/Account/Profile(\\?continue)?"));
        mvc.perform(post("/Admin/Account/Logout").session(session)).andExpect(status().isForbidden());
        mvc.perform(post("/Admin/Account/Logout").session(session).with(csrf())).andExpect(redirectedUrl("/Admin/Account/Login"));
        assertThat(session.isInvalid()).isTrue();
    }

    private void rejects(String portal, String submitted) throws Exception {
        mvc.perform(post("/login").with(csrf()).param("portal", portal).param("username", login)
                        .param("password", submitted))
                .andExpect(redirectedUrl("/login?error&portal=" + portal));
    }
}
