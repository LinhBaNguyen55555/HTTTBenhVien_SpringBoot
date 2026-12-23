package com.benhvien.htttbenhvien;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import java.time.LocalDate;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource("classpath:hospital-test.properties")
class AppointmentValidationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    private final LocalDate day = LocalDate.now().plusDays(3);
    private final String tag = "Form-" + UUID.randomUUID().toString().substring(0,8);
    private int patient, doctor, relative;

    private int number(String sql, Object... args) {
        return db.queryForObject(sql, Integer.class, args);
    }

    @BeforeEach
    void fixtures() {
        assertThat(db.queryForObject("SELECT DB_NAME()", String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        int dept = number("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)", tag);
        doctor = number("INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')", dept,tag);
        patient = number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)", tag);
        relative = number("""
                INSERT dbo.Patients(FullName,DOB,Gender,CreatedByPatientId)
                OUTPUT inserted.PatientID VALUES(?,'20010101',1,?)
                """, tag + "-family", patient);
    }

    private RequestPostProcessor as(Workspace role) {
        boolean personal = role == Workspace.PATIENT;
        var actor = new HospitalPrincipal(1,personal ? null : doctor,personal ? patient : null,tag,role);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(actor, null,
                AuthorityUtils.createAuthorityList("ROLE_" + role.name())));
    }

    private int shift(String period, boolean open, int max) {
        return number("""
                INSERT dbo.DoctorSchedules(DoctorID,WorkDate,ShiftType,IsAvailable,MaxAppointments)
                OUTPUT inserted.ScheduleID VALUES(?,?,?,?,?)
                """, doctor, day, period, open, max);
    }

    private MockHttpServletRequestBuilder online(String slot) {
        return post("/Booking/Index").with(as(Workspace.PATIENT)).with(csrf())
                .param("AppDate", day.toString()).param("DoctorId", ""+doctor).param("TimeSlot", slot);
    }

    private MockHttpServletRequestBuilder staff(String action, int person, int schedule, String time, String state) {
        return post("/Admin/Appointment/" + action).with(as(Workspace.RECEPTION)).with(csrf())
                .param("PatientId", ""+person).param("ScheduleId", ""+schedule)
                .param("TimeSlot", time).param("Status", state).param("Reason", tag);
    }

    private int visits() {
        return number("SELECT COUNT(*) FROM dbo.Appointments WHERE DoctorID=?", doctor);
    }

    @Test
    void duplicateIsBlockedBeforeProfileWriteEvenWithoutRoster() throws Exception {
        mvc.perform(online("08:00")).andExpect(redirectedUrl("/Booking/Index"));
        mvc.perform(online("08:00").param("Patient.Email","draft@example.org"))
                .andExpect(model().attribute("formError",containsString("đã có lịch")))
                .andExpect(content().string(containsString("draft@example.org")));
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND Email IS NULL",patient)).isOne();
        assertThat(visits()).isOne();
        mvc.perform(online("09:00")).andExpect(redirectedUrl("/Booking/Index"));
        assertThat(visits()).isEqualTo(2);
    }

    @Test
    void closedOrWrongShiftIsRejectedEvenWithoutScheduleId() throws Exception {
        int morning = shift("Sáng",false,4);
        int afternoon = shift("Chiều",true,4);
        mvc.perform(online("08:00")).andExpect(model().attribute("formError",containsString("đã đóng")));
        mvc.perform(online("08:00").param("ScheduleId",""+morning)).andExpect(model().attributeExists("formError"));
        mvc.perform(online("08:00").param("ScheduleId",""+afternoon)).andExpect(model().attributeExists("formError"));
        mvc.perform(online("13:00").param("ScheduleId",""+morning)).andExpect(model().attributeExists("formError"));
        assertThat(visits()).isZero();
        mvc.perform(online("13:00")).andExpect(model().attributeExists("formError"));
        mvc.perform(online("13:30")).andExpect(redirectedUrl("/Booking/Index"));
        assertThat(number("SELECT ScheduleID FROM dbo.Appointments WHERE PatientID=?",patient)).isEqualTo(afternoon);
    }

    @Test
    void unavailablePeriodCannotBeReplacedByAnotherShift() throws Exception {
        shift("Chiều",true,5);
        mvc.perform(online("07:00")).andExpect(model().attributeExists("formError"));
        assertThat(visits()).isZero();
    }

    @Test
    void staffAndPatientsShareCapacityAndCancelledAppointmentsFreeTheirPlace() throws Exception {
        int morning = shift("Sáng",true,1);
        mvc.perform(online("08:00")).andExpect(redirectedUrl("/Booking/Index"));
        mvc.perform(staff("Create",relative,morning,"08:30","New")).andExpect(model().attributeExists("error"));
        mvc.perform(online("09:00")).andExpect(model().attributeExists("formError"));
        int app = number("SELECT AppID FROM dbo.Appointments WHERE ScheduleID=?",morning);
        mvc.perform(staff("Edit/"+app,patient,morning,"09:00","Confirmed")).andExpect(flash().attributeExists("success"));
        mvc.perform(staff("Edit/"+app,patient,morning,"09:00","Cancelled")).andExpect(flash().attributeExists("success"));
        mvc.perform(online("09:00")).andExpect(redirectedUrl("/Booking/Index"));
        assertThat(visits()).isEqualTo(2);
        mvc.perform(staff("Edit/"+app,patient,morning,"09:00","New")).andExpect(model().attributeExists("error"));
    }

    @Test
    void earlierOnlineAppointmentsStillUseCapacityWhenScheduleIsPublishedLater() throws Exception {
        mvc.perform(online("07:00")).andExpect(redirectedUrl("/Booking/Index"));
        int morning = shift("Sáng",true,1);
        mvc.perform(staff("Create",relative,morning,"08:00","New")).andExpect(model().attributeExists("error"));
        mvc.perform(online("10:00")).andExpect(model().attributeExists("formError"));
        assertThat(visits()).isOne();
    }

    @Test
    void samePatientCannotBeBookedTwiceAcrossChannelsAndCanStillCancel() throws Exception {
        int morning = shift("Sáng",true,10);
        mvc.perform(staff("Create",patient,morning,"08:00","New")).andExpect(flash().attributeExists("success"));
        mvc.perform(online("08:00")).andExpect(model().attribute("formError",containsString("đã có lịch")));
        mvc.perform(staff("Create",patient,morning,"08:00","New")).andExpect(model().attributeExists("error"));
        mvc.perform(staff("Create",relative,morning,"08:00","New")).andExpect(flash().attributeExists("success"));
        int app = number("SELECT AppID FROM dbo.Appointments WHERE PatientID=?",patient);
        db.update("UPDATE dbo.DoctorSchedules SET IsAvailable=0 WHERE ScheduleID=?",morning);
        mvc.perform(staff("Edit/"+app,patient,morning,"09:00","Confirmed")).andExpect(model().attributeExists("error"));
        mvc.perform(staff("Edit/"+app,patient,morning,"08:00","Cancelled")).andExpect(flash().attributeExists("success"));
        mvc.perform(staff("Edit/"+app,patient,morning,"08:00","Confirmed")).andExpect(model().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM dbo.Appointments WHERE AppID=? AND Status='Cancelled'",app)).isOne();
    }

    @Test
    void scheduleWithPatientsMayCloseButCannotBeMovedOrShrunkBelowItsBookings() throws Exception {
        int morning = shift("Sáng",true,4);
        mvc.perform(online("08:00")).andExpect(redirectedUrl("/Booking/Index"));
        mvc.perform(staff("Create",relative,morning,"08:00","New")).andExpect(flash().attributeExists("success"));
        mvc.perform(editShift(morning,"Chiều","4")).andExpect(model().attributeExists("error"));
        mvc.perform(editShift(morning,"Sáng","1")).andExpect(model().attributeExists("error"));
        mvc.perform(editShift(morning,"Sáng","2")).andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT COUNT(*) FROM dbo.DoctorSchedules WHERE ScheduleID=? AND IsAvailable=0 AND ShiftType=N'Sáng' AND MaxAppointments=2",morning)).isOne();
    }

    private MockHttpServletRequestBuilder editShift(int schedule, String shift, String max) {
        return post("/Admin/DoctorSchedule/Edit/"+schedule).with(as(Workspace.ADMIN)).with(csrf())
                .param("ScheduleId",""+schedule).param("WorkDate",day.toString()).param("DoctorId",""+doctor)
                .param("ShiftType",shift).param("MaxAppointments",max);
    }

    @Test
    void relativeMayUseSameSlotWithIndependentProfileAndOmittedGenderIsPreserved() throws Exception {
        shift("Sáng",true,4);
        mvc.perform(online("08:00")).andExpect(redirectedUrl("/Booking/Index"));
        mvc.perform(online("08:00").param("BookingType","relative").param("SelectedRelativeId",""+relative)
                .param("Patient.FullName",tag+"-family").param("Patient.Phone","0900000000")
                .param("Patient.Email","relative@example.org").param("Patient.CitizenId",tag)
                .param("Patient.BhytCode","GD"+tag).param("Patient.Address","Vinh")
                .param("Patient.Occupation","Worker").param("Patient.WorkplaceOrSchool","School"))
                .andExpect(redirectedUrl("/Booking/Index"));
        assertThat(number("""
                SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND Gender=1 AND CitizenID=? AND BHYT_Code=?
                AND Email='relative@example.org' AND Address='Vinh' AND Occupation='Worker' AND WorkplaceOrSchool='School'
                """,relative,tag,"GD"+tag)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND CitizenID IS NULL AND Email IS NULL",patient)).isOne();
        assertThat(visits()).isEqualTo(2);
    }

    @Test
    void profileErrorsRestoreDraftAndNeverWriteInvalidDatesOrEmails() throws Exception {
        for (String[] invalid : new String[][]{
                {day.toString(), "valid@example.org", "Ngày sinh"},
                {"1990-01-01", "invalid-email", "email"},
                {"1990-01-01", "test..user@example.org", "email"},
                {"1990-01-01", "test@wrong..domain", "email"}}) {
            mvc.perform(post("/Profile/Edit").with(as(Workspace.PATIENT)).with(csrf())
                            .param("FullName",tag+" draft").param("Dob",invalid[0]).param("Email",invalid[1])
                            .param("Gender","false").param("Occupation","Draft occupation"))
                    .andExpect(status().isOk()).andExpect(model().attribute("error",containsString(invalid[2])))
                    .andExpect(content().string(containsString("Draft occupation")));
        }
        assertThat(number("""
                SELECT COUNT(*) FROM dbo.Patients WHERE PatientID=? AND FullName=? AND DOB='19800101'
                 AND Email IS NULL AND Gender=1 AND Occupation IS NULL
                """,patient,tag)).isOne();
    }

    @Test
    void acceptsTodayAndAnEmailWithPlusAddressing() throws Exception {
        mvc.perform(post("/Profile/Edit").with(as(Workspace.PATIENT)).with(csrf())
                        .param("FullName",tag).param("Dob",LocalDate.now().toString()).param("Gender","true")
                        .param("Email"," user+book@example.org "))
                .andExpect(redirectedUrl("/Profile/Index"));
        mvc.perform(get("/Profile/Edit").with(as(Workspace.PATIENT)))
                .andExpect(content().string(containsString("user+book@example.org")));
    }

    @Test
    void bookingRejectsInvalidPersonalDataBeforeSaving() throws Exception {
        mvc.perform(online("08:00").param("Patient.Dob",day.toString()))
                .andExpect(model().attribute("formError",containsString("Ngày sinh")));
        mvc.perform(online("08:00").param("Patient.Email","a@@example.org"))
                .andExpect(model().attribute("formError",containsString("email")));
        assertThat(visits()).isZero();
    }

    @Test
    void portalHidesUnknownDoctorsAndFullShiftsUntilCancelled() throws Exception {
        mvc.perform(get("/Booking/GetTimeSlots").with(as(Workspace.PATIENT))
                        .param("doctorId","-1").param("date",day.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        int morning = shift("Sáng",true,1);
        mvc.perform(online("08:30")).andExpect(redirectedUrl("/Booking/Index"));
        var slots = get("/Booking/GetTimeSlots").with(as(Workspace.PATIENT))
                .param("doctorId",""+doctor).param("date",day.toString());
        mvc.perform(slots).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        int id = number("SELECT AppID FROM Appointments WHERE ScheduleID=?",morning);
        mvc.perform(post("/Admin/ReceptionWorkspace/CancelAppointment").with(as(Workspace.RECEPTION)).with(csrf())
                        .param("id",""+id).param("reason","Đổi lịch"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(slots).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(8));
    }

    @Test
    void portalUsesPublishedHalfHoursIncludingEvenings() throws Exception {
        shift("Sáng", true, 3);
        shift("Chiều", false, 3);
        int evening = shift("Tối", true, 3);
        mvc.perform(get("/Booking/GetTimeSlots").with(as(Workspace.PATIENT))
                        .param("doctorId", "" + doctor).param("date", day.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(14))
                .andExpect(jsonPath("$[0].value").value("07:30"))
                .andExpect(jsonPath("$[8].scheduleId").value(evening))
                .andExpect(jsonPath("$[13].value").value("20:30"));
        mvc.perform(online("07:00")).andExpect(model().attributeExists("formError"));
        mvc.perform(online("18:30")).andExpect(redirectedUrl("/Booking/Index"));
        assertThat(number("SELECT ScheduleID FROM dbo.Appointments WHERE PatientID=?",patient)).isEqualTo(evening);
    }

    @Test
    void closedShiftBlocksConfirmationAndFutureVisitCannotCheckIn() throws Exception {
        String desk="/Admin/ReceptionWorkspace/";
        int morning=shift("Sáng",true,5);
        shift("Chiều",true,5);
        mvc.perform(online("08:00")).andExpect(redirectedUrl("/Booking/Index"));
        mvc.perform(online("14:00")).andExpect(redirectedUrl("/Booking/Index"));
        int am=number("SELECT AppID FROM Appointments WHERE PatientID=? AND ScheduleID=?",patient,morning);
        int pm=number("SELECT AppID FROM Appointments WHERE PatientID=? AND TimeSlot='14:00'",patient);
        db.update("UPDATE DoctorSchedules SET IsAvailable=0 WHERE ScheduleID=?",morning);
        mvc.perform(post(desk+"UpdateStatus").with(as(Workspace.RECEPTION)).with(csrf())
                .param("id",""+am).param("status","Confirmed")).andExpect(flash().attributeExists("error"));
        mvc.perform(staff("Edit/"+am,patient,morning,"08:00","Confirmed")).andExpect(model().attributeExists("error"));
        mvc.perform(post(desk+"AutoConfirmAll").with(as(Workspace.RECEPTION)).with(csrf()))
                .andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT COUNT(*) FROM Appointments WHERE AppID=? AND Status='ChoXacNhan'",am)).isOne();
        db.update("INSERT dbo.DoctorSchedules(DoctorID,WorkDate,ShiftType,IsAvailable) VALUES(?,?,N'Sáng',1)",doctor,LocalDate.now());
        mvc.perform(post(desk+"CheckIn").with(as(Workspace.RECEPTION)).with(csrf())
                .param("appointmentId",""+pm).param("doctorId",""+doctor)).andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM MedicalRecords WHERE AppointmentID=?",pm)).isZero();
        assertThat(number("SELECT COUNT(*) FROM Appointments WHERE AppID=? AND Status='Confirmed'",pm)).isOne();
    }

    @Test
    void webVisitAppearsAsNewAndCanBeCancelledWithoutAssigningShift() throws Exception {
        mvc.perform(online("08:00")).andExpect(redirectedUrl("/Booking/Index"));
        int app=number("SELECT AppID FROM Appointments WHERE PatientID=?",patient);
        mvc.perform(get("/Admin/Appointment/Index").with(as(Workspace.RECEPTION))
                        .param("searchString",tag).param("statusFilter","New"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("08:00")))
                .andExpect(model().attribute("counts", java.util.Map.of("New",1)));
        mvc.perform(post("/Admin/Appointment/Edit/"+app).with(as(Workspace.RECEPTION)).with(csrf())
                .param("Status","Cancelled")).andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT COUNT(*) FROM Appointments WHERE AppID=? AND ScheduleID IS NULL AND Status='Cancelled'",app)).isOne();
    }

    @Test
    void rejectShortNumbersBeforeCreatingPatients() throws Exception {
        mvc.perform(post("/Admin/ReceptionWorkspace/WalkIn").with(as(Workspace.RECEPTION)).with(csrf())
                .param("FullName",tag+" short").param("PhoneNumber","12345").param("DoctorId",""+doctor)
                .param("Gender","Nam").param("DateOfBirth","2000-01-01"))
                .andExpect(flash().attribute("error",containsString("điện thoại")));
        mvc.perform(online("08:00").param("BookingType","relative").param("Patient.FullName",tag+" short")
                .param("Patient.Phone","123").param("Patient.Dob","2000-01-01"))
                .andExpect(model().attribute("formError",containsString("điện thoại")));
        assertThat(number("SELECT COUNT(*) FROM Patients WHERE FullName=?",tag+" short")).isZero();
    }

    @Test
    void receptionAndDirectoryEnforceTheSamePatientChecks() throws Exception {
        for (String[] invalid : new String[][] {
                {day.toString(),"valid@example.org","Ngày sinh"}, {"1980-01-01","wrong","email"}}) {
            mvc.perform(post("/Admin/Patient/Create").with(as(Workspace.RECEPTION)).with(csrf())
                            .param("FullName",tag+" new").param("Phone","0900000000").param("CitizenId",tag)
                            .param("Gender","true").param("Dob",invalid[0]).param("Email",invalid[1]))
                    .andExpect(model().attribute("error",containsString(invalid[2])));
            mvc.perform(post("/Admin/ReceptionWorkspace/WalkIn").with(as(Workspace.RECEPTION)).with(csrf())
                            .param("FullName",tag+" new").param("PhoneNumber","0900000000").param("DoctorId",""+doctor)
                            .param("Gender","Nam").param("DateOfBirth",invalid[0]).param("Email",invalid[1]))
                    .andExpect(flash().attribute("error",containsString(invalid[2])))
                    .andExpect(flash().attributeExists("intakeDraft"));
        }
        assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE FullName=?",tag+" new")).isZero();
        assertThat(number("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE DoctorID=?",doctor)).isZero();
    }
}
