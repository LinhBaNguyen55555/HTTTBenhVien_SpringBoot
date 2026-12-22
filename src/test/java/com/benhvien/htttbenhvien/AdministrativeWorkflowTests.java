package com.benhvien.htttbenhvien;

import com.benhvien.htttbenhvien.dto.response.AdminDashboard;
import com.benhvien.htttbenhvien.dto.response.StaffProfile;
import com.benhvien.htttbenhvien.security.HospitalAuthenticationProvider;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jsoup.Jsoup;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource("classpath:hospital-test.properties")
@Transactional
class AdministrativeWorkflowTests {
    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    private final String tag = "AdminTest-" + UUID.randomUUID().toString().substring(0, 8);
    private int department, doctor, account;

    @BeforeEach
    void prepare() {
        assertThat(db.queryForObject("SELECT DB_NAME()", String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        department = id("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)", tag);
        doctor = employee(tag);
        account = id("""
                INSERT dbo.Accounts(EmpID,Username,Password,RoleName,IsActive)
                OUTPUT inserted.AccountID VALUES(?,?,?,'Doctor',1)
                """, doctor, tag, HospitalAuthenticationProvider.legacyStaffHash("Current-test-only"));
    }

    private int id(String sql, Object... args) {
        return db.queryForObject(sql, Integer.class, args);
    }

    private int employee(String name) {
        return id("INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",
                department, name);
    }

    private int patient() {
        return id("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)", tag);
    }

    private RequestPostProcessor as(Workspace role) {
        var principal = new HospitalPrincipal(account, doctor, null, tag, role);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(principal, null,
                AuthorityUtils.createAuthorityList("ROLE_" + role.name())));
    }

    @Test
    void duplicateUsernameAndLinkedEmployeeDoNotCreateAccountsOrEchoPassword() throws Exception {
        int other = employee(tag + "-other");
        int before = id("SELECT COUNT(*) FROM dbo.Accounts");
        for (int employee : List.of(other, doctor)) {
            String username = employee == other ? tag : tag + "-other";
            String error = employee == other ? "Tên đăng nhập đã tồn tại." : "Nhân viên đã có tài khoản.";
            var result = mvc.perform(post("/Admin/Account/Create").with(as(Workspace.ADMIN)).with(csrf())
                            .param("Username", username).param("RoleName", "Doctor")
                            .param("EmpId", String.valueOf(employee)).param("Password", "Password-test-only"))
                    .andExpect(status().isOk()).andExpect(view().name("Areas/Admin/Account/Create"))
                    .andExpect(model().attribute("error", error)).andExpect(model().attribute("username", username))
                    .andExpect(model().attribute("empId", employee)).andReturn();
            assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).doesNotContain("Password-test-only");
        }
        assertThat(id("SELECT COUNT(*) FROM dbo.Accounts")).isEqualTo(before);
    }

    @Test
    void passwordMismatchKeepsDraftButDoesNotUpdateProfile() throws Exception {
        String draft = tag + "-draft";
        var result = mvc.perform(post("/Admin/Account/Profile").with(as(Workspace.DOCTOR)).with(csrf())
                        .param("FullName", draft).param("Email", "draft@example.org")
                        .param("OldPassword", "Current-test-only").param("NewPassword", "New-test-only")
                        .param("ConfirmNewPassword", "Other-test-only"))
                .andExpect(status().isOk()).andExpect(model().attribute("error", "Mật khẩu xác nhận không khớp."))
                .andReturn();
        var profile = (StaffProfile) result.getModelAndView().getModel().get("profile");
        assertThat(profile.FullName()).isEqualTo(draft);
        assertThat(profile.Email()).isEqualTo("draft@example.org");
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("Current-test-only", "New-test-only", "Other-test-only");
        assertThat(db.queryForObject("SELECT FullName FROM dbo.Employees WHERE EmpID=?", String.class, doctor)).isEqualTo(tag);
        assertThat(db.queryForObject("SELECT Password FROM dbo.Accounts WHERE AccountID=?", String.class, account))
                .isEqualTo(HospitalAuthenticationProvider.legacyStaffHash("Current-test-only"));
    }

    @Test
    void invalidStaffContactInformationDoesNotChangeProfile() throws Exception {
        for (String[] invalid : new String[][]{{"not-an-email","0900000000"},{"staff@example.org","0".repeat(16)}}) {
            mvc.perform(post("/Admin/Account/Profile").with(as(Workspace.DOCTOR)).with(csrf())
                            .param("FullName", tag + "-draft").param("Email", invalid[0]).param("Phone",invalid[1]))
                    .andExpect(status().isOk()).andExpect(model().attributeExists("error"));
        }
        assertThat(db.queryForObject("SELECT FullName FROM dbo.Employees WHERE EmpID=?", String.class, doctor)).isEqualTo(tag);
    }

    private int schedule(LocalDate date, String shift) {
        return id("""
                INSERT dbo.DoctorSchedules(DoctorID,WorkDate,ShiftType,IsAvailable,MaxAppointments)
                OUTPUT inserted.ScheduleID VALUES(?,?,?,1,10)
                """, doctor, date, shift);
    }

    @Test
    void scheduleEditRendersSelectedDoctorAndKeepsOriginalShiftOnConflict() throws Exception {
        LocalDate day = LocalDate.now().plusDays(3);
        schedule(day, "Sáng");
        int second = schedule(day, "Chiều");
        String path = "/Admin/DoctorSchedule/Edit/" + second;
        var response = mvc.perform(get(path).with(as(Workspace.ADMIN))).andExpect(status().isOk()).andReturn().getResponse();
        var html = Jsoup.parse(response.getContentAsString(StandardCharsets.UTF_8));
        assertThat(html.selectFirst("#ScheduleId").val()).isEqualTo(String.valueOf(second));
        assertThat(html.selectFirst("#DoctorId option[selected]").val()).isEqualTo(String.valueOf(doctor));
        assertThat(html.selectFirst("#WorkDate").val()).isEqualTo(day.toString());
        var failed = mvc.perform(post(path).with(as(Workspace.ADMIN)).with(csrf())
                        .param("ScheduleId", String.valueOf(second)).param("DoctorId", String.valueOf(doctor))
                        .param("WorkDate", day.toString()).param("ShiftType", "Sáng").param("MaxAppointments", "11")
                        .param("IsAvailable", "true").param("Notes", tag))
                .andExpect(status().isOk()).andExpect(view().name("Areas/Admin/DoctorSchedule/Edit"))
                .andExpect(model().attribute("error", "Bác sĩ này đã có lịch làm việc trong ca và ngày được chọn."))
                .andReturn();
        var form = Jsoup.parse(failed.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(form.selectFirst("#Notes").val()).isEqualTo(tag);
        assertThat(form.selectFirst("#MaxAppointments").val()).isEqualTo("11");
        assertThat(id("SELECT COUNT(*) FROM dbo.DoctorSchedules WHERE ScheduleID=? AND ShiftType=N'Chiều' AND MaxAppointments=10",
                second)).isOne();
    }

    @Test
    void receptionMayViewSchedulesButMayNotDeleteOrToggleAccounts() throws Exception {
        int shift = schedule(LocalDate.now().plusDays(4), "Sáng");
        mvc.perform(get("/Admin/DoctorSchedule/Index").with(as(Workspace.RECEPTION))
                        .param("doctorId", String.valueOf(doctor)))
                .andExpect(status().isOk()).andExpect(model().attribute("selectedDoctor", String.valueOf(doctor)));
        mvc.perform(post("/Admin/DoctorSchedule/Delete/" + shift).with(as(Workspace.RECEPTION)).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/Admin/Account/ToggleStatus/" + account).with(as(Workspace.RECEPTION)).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(id("SELECT COUNT(*) FROM dbo.DoctorSchedules WHERE ScheduleID=?", shift)).isOne();
        assertThat(id("SELECT COUNT(*) FROM dbo.Accounts WHERE AccountID=? AND IsActive=1", account)).isOne();
    }

    private AdminDashboard.Stats stats(int days) throws Exception {
        int period = days == 30 ? 30 : 7;
        var dashboard = mvc.perform(get("/Admin/Home/Index").with(as(Workspace.ADMIN)).param("days", String.valueOf(days)))
                .andExpect(status().isOk()).andExpect(view().name("Areas/Admin/Home/Index"))
                .andExpect(model().attribute("period", period)).andReturn().getModelAndView().getModel();
        var counts = (List<?>) dashboard.get("chartData");
        var stats = (AdminDashboard.Stats) dashboard.get("stats");
        assertThat((List<?>) dashboard.get("chartLabels")).hasSize(period);
        assertThat(counts).hasSize(period);
        assertThat(counts.getLast()).isEqualTo(stats.todayAppointments());
        return stats;
    }

    @Test
    void dashboardCountsPendingTodayWithThirtyDayAndFallbackPeriods() throws Exception {
        var before = stats(7);
        int patient = patient();
        for (int offset : List.of(-1, 0, 1)) {
            db.update("INSERT dbo.Appointments(PatientID,DoctorID,AppDate,TimeSlot,Status) VALUES(?,?,?,'10:00','Pending')",
                    patient, doctor, LocalDate.now().plusDays(offset));
        }
        var after = stats(30);
        assertThat(after.totalPatients()).isEqualTo(before.totalPatients() + 1);
        assertThat(after.todayAppointments()).isEqualTo(before.todayAppointments() + 1);
        assertThat(after.pendingToday()).isEqualTo(before.pendingToday() + 1);
        assertThat(stats(14)).isEqualTo(after);
    }

    @Test
    void monthlyRevenueOnlyIncludesPaidInvoicesWithinMonth() throws Exception {
        int patient = patient();
        long before = Long.parseLong(stats(7).monthlyRevenue().replace(".", ""));
        LocalDate today = LocalDate.now();
        for (int offset : List.of(-1, 0, 1)) {
            int record = id("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)", patient, doctor);
            db.update("""
                    INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,PatientAmount,Status,PaymentMethod,PaymentDate)
                    VALUES(?,?,250000,250000,'Paid',N'Tiền mặt',?)
                    """, patient, record, today.plusMonths(offset));
        }
        int pending = id("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)", patient, doctor);
        db.update("INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,Status,PaymentDate) VALUES(?,?,150000,'Pending',?)",
                patient, pending, today);
        assertThat(Long.parseLong(stats(30).monthlyRevenue().replace(".", ""))).isEqualTo(before + 250000);
    }

    @Test
    void databaseStatusKeepsExistingResponse() throws Exception {
        mvc.perform(get("/test-db")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").value("HTTTBENHVIEN_SPRING_TEST"));
    }
}
