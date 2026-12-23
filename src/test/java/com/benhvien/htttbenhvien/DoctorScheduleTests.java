package com.benhvien.htttbenhvien;

import com.benhvien.htttbenhvien.security.*;
import com.benhvien.htttbenhvien.service.PatientBookingService;
import java.time.LocalDate;
import java.util.*;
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
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource("classpath:hospital-test.properties")
class DoctorScheduleTests {
    static final String BASE="/Admin/DoctorSchedule/";
    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    @Autowired PatientBookingService bookings;
    String label="Ca thử "+UUID.randomUUID().toString().substring(0,8);
    String day=LocalDate.now().plusDays(3).toString();
    int doctor;
    RequestPostProcessor admin;

    @BeforeEach void setup() {
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,label);
        doctor=db.queryForObject("INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",Integer.class,dept,label);
        admin=as(Workspace.ADMIN);
    }

    @Test void pastShiftsAreMarkedEndedAndExcludedFromNewAppointments() throws Exception {
        String yesterday=LocalDate.now().minusDays(1).toString();
        db.update("INSERT dbo.DoctorSchedules(DoctorID,WorkDate,ShiftType,IsAvailable) VALUES(?,?,N'Sáng',1)",doctor,yesterday);
        mvc.perform(get(BASE+"Index").with(admin).param("filterDate",yesterday).param("doctorId",""+doctor))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Đã kết thúc")))
                .andExpect(content().string(not(containsString("Đang nhận khách"))));
        mvc.perform(get("/Admin/Appointment/Create").with(as(Workspace.DOCTOR)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Chưa có ca trực phù hợp")));
    }

    @Test void slotListsMatchOriginalShiftsAndIgnoreUnknownSchedules() throws Exception {
        var reception=as(Workspace.RECEPTION);
        String url="/Admin/Appointment/GetTimeSlots";
        for (String[] shift : new String[][] {
                {"Sáng","07:30","08:00","08:30","09:00","09:30","10:00","10:30","11:00"},
                {"Chiều","13:30","14:00","14:30","15:00","15:30","16:00","16:30","17:00"},
                {"Tối","18:00","18:30","19:00","19:30","20:00","20:30"}}) {
            int id=db.queryForObject("INSERT dbo.DoctorSchedules(DoctorID,WorkDate,ShiftType,IsAvailable) OUTPUT inserted.ScheduleID VALUES(?,?,?,1)",
                    Integer.class,doctor,day,shift[0]);
            mvc.perform(get(url).with(reception).param("scheduleId",""+id))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$",org.hamcrest.Matchers.contains(java.util.Arrays.copyOfRange(shift,1,shift.length))));
        }
        mvc.perform(get(url).with(reception).param("scheduleId","-1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }

    private RequestPostProcessor as(Workspace role) {
        var actor=new HospitalPrincipal(1,doctor,null,label,role);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(actor,null,AuthorityUtils.createAuthorityList("ROLE_"+role)));
    }

    private MockHttpServletRequestBuilder submit(String page) {
        return post(BASE+page).with(admin).with(csrf()).param("WorkDate",day).param("DoctorId",""+doctor)
            .param("ShiftType","Sáng").param("MaxAppointments","12").param("Notes",label);
    }

    @Test void cannotCreateOrMoveShiftsIntoThePastButTodayIsValid() throws Exception {
        LocalDate today = LocalDate.now();
        mvc.perform(get(BASE+"Create").with(admin))
                .andExpect(content().string(containsString("min=\""+today+"\"")));
        day=today.minusDays(1).toString();
        mvc.perform(submit("Create")).andExpect(model().attribute("error",containsString("ngày đã qua")));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM DoctorSchedules WHERE DoctorID=?",Integer.class,doctor)).isZero();
        day=today.toString();
        mvc.perform(submit("Create")).andExpect(flash().attributeExists("success"));
        int id=db.queryForObject("SELECT ScheduleID FROM DoctorSchedules WHERE DoctorID=?",Integer.class,doctor);
        mvc.perform(get(BASE+"Edit/"+id).with(admin))
                .andExpect(content().string(containsString("min=\""+today+"\"")));
        day=today.minusDays(1).toString();
        mvc.perform(submit("Edit/"+id)).andExpect(model().attribute("error",containsString("ngày đã qua")));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM DoctorSchedules WHERE ScheduleID=? AND WorkDate=?",
                Integer.class,id,today)).isOne();
    }

    @Test void adminManagesShiftReceptionReadsAndDoctorSeesItOnPersonalCalendar() throws Exception {
        mvc.perform(get(BASE+"Create").with(admin)).andExpect(status().isOk()).andExpect(content().string(containsString("value=\"20\"")));
        mvc.perform(submit("Create").param("IsAvailable","true","false")).andExpect(flash().attributeExists("success"));
        int id=db.queryForObject("SELECT ScheduleID FROM dbo.DoctorSchedules WHERE DoctorID=?",Integer.class,doctor);
        mvc.perform(submit("Create")).andExpect(status().isOk()).andExpect(content().string(containsString("Bác sĩ này đã có lịch làm việc")));
        mvc.perform(get(BASE+"Index").with(as(Workspace.RECEPTION)).param("filterDate",day).param("doctorId",""+doctor))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Đang nhận khách"))).andExpect(content().string(not(containsString("Thêm lịch trực mới"))));
        mvc.perform(get(BASE+"Edit/"+id).with(as(Workspace.RECEPTION))).andExpect(status().isForbidden());
        mvc.perform(get(BASE+"Edit/"+id).with(admin)).andExpect(status().isOk()).andExpect(content().string(containsString(label)));
        mvc.perform(submit("Edit/"+id).param("ScheduleId",""+id)).andExpect(flash().attributeExists("success"));
        mvc.perform(get(BASE+"Personal").with(as(Workspace.DOCTOR))).andExpect(status().isOk()).andExpect(content().string(containsString("Đã đóng")));
        mvc.perform(get(BASE+"Delete/"+id).with(admin)).andExpect(content().string(containsString(label)));
        mvc.perform(post(BASE+"Delete").with(admin).with(csrf()).param("ScheduleId",""+id)).andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.DoctorSchedules WHERE ScheduleID=?",Integer.class,id)).isZero();
    }

    @Test void appointmentFormsUseSelectedShiftAndAllocateQueueNumbers() throws Exception {
        mvc.perform(submit("Create").param("IsAvailable","true")).andExpect(flash().attributeExists("success"));
        int schedule=db.queryForObject("SELECT ScheduleID FROM dbo.DoctorSchedules WHERE DoctorID=?",Integer.class,doctor);
        int patient=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",Integer.class,label);
        String base="/Admin/Appointment/";
        var reception=as(Workspace.RECEPTION);
        mvc.perform(get(base+"Create").with(reception)).andExpect(status().isOk())
           .andExpect(content().string(containsString("name=\"ScheduleId\""))).andExpect(content().string(containsString("name=\"TimeSlot\"")));
        mvc.perform(get(base+"GetTimeSlots").with(reception).param("scheduleId",""+schedule)).andExpect(jsonPath("$[0]").value("07:30"))
           .andExpect(jsonPath("$[7]").value("11:00"));
        int second=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19810101',1)",Integer.class,label+" 2");
        for(int i=1;i<=2;i++) {
            mvc.perform(post(base+"Create").with(reception).with(csrf()).param("ScheduleId",""+schedule).param("PatientId",""+(i==1?patient:second))
                .param("TimeSlot","08:30").param("Status","New").param("Reason",label)).andExpect(flash().attributeExists("success"));
            assertThat(db.queryForObject("SELECT TOP(1) Notes FROM dbo.Appointments WHERE ScheduleID=? ORDER BY AppID DESC",String.class,schedule)).startsWith("[STT: "+i+"]");
        }
        int id=db.queryForObject("SELECT MIN(AppID) FROM dbo.Appointments WHERE ScheduleID=?",Integer.class,schedule);
        mvc.perform(get(base+"Index").with(as(Workspace.DOCTOR)).param("searchString",label).param("statusFilter","New"))
           .andExpect(status().isOk()).andExpect(content().string(containsString("08:30")));
        var outsider=new HospitalPrincipal(9,doctor+1,null,"Bác sĩ khác",Workspace.DOCTOR);
        mvc.perform(get(base+"Details/"+id).with(authentication(UsernamePasswordAuthenticationToken.authenticated(outsider,null,
                AuthorityUtils.createAuthorityList("ROLE_DOCTOR"))))).andExpect(status().isNotFound());
        mvc.perform(get(base+"Details/"+id).with(reception)).andExpect(status().isOk()).andExpect(content().string(containsString(label)));
        mvc.perform(get(base+"Edit/"+id).with(reception)).andExpect(status().isOk()).andExpect(content().string(containsString("data-current=\"08:30\"")));
        mvc.perform(post(base+"Edit/"+id).with(reception).with(csrf()).param("ScheduleId",""+schedule).param("PatientId",""+patient)
                .param("TimeSlot","14:00").param("Status","Confirmed").param("Reason",label))
                .andExpect(status().isOk()).andExpect(model().attributeExists("error"));
        mvc.perform(post(base+"Edit/"+id).with(reception).with(csrf()).param("ScheduleId",""+schedule).param("PatientId",""+patient)
                .param("TimeSlot","09:00").param("Status","Confirmed").param("Reason",label).param("Notes","[STT: 1]"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(get(base+"Delete/"+id).with(reception)).andExpect(status().isOk());
        mvc.perform(post(base+"Delete").with(reception).with(csrf()).param("AppId",""+id)).andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Appointments WHERE ScheduleID=?",Integer.class,schedule)).isOne();
    }

    @Test void bookedShiftKeepsItsAppointment() throws Exception {
        mvc.perform(submit("Create").param("IsAvailable","true")).andExpect(flash().attributeExists("success"));
        int id=db.queryForObject("SELECT ScheduleID FROM dbo.DoctorSchedules WHERE DoctorID=?",Integer.class,doctor);
        int patient=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",Integer.class,label);
        bookings.book(patient,Map.of("DoctorId",""+doctor,"AppDate",day,"TimeSlot","08:00","ScheduleId",""+id,"Reason",label));
        mvc.perform(post(BASE+"Delete/"+id).with(admin).with(csrf())).andExpect(flash().attributeExists("error"));
        assertThat(db.queryForObject("SELECT ScheduleID FROM dbo.Appointments WHERE PatientID=?",Integer.class,patient)).isEqualTo(id);
    }
}
