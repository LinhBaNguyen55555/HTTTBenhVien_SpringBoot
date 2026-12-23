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
class DoctorWorkspaceTests {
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
    @Test void autoConfirmIncludesFutureButNotEarlierOrCancelledAppointments() throws Exception {
        var receptionist=portal(Workspace.RECEPTION,doctor,null);
        String url="/Admin/ReceptionWorkspace/AutoConfirmAll";
        int[] ids=new int[4];
        String[] states={"Pending","Chờ xác nhận","ChoXacNhan","Cancelled"};
        for (int k=0;k<ids.length;k++) {
            ids[k]=number("INSERT dbo.Appointments(DoctorID,PatientID,AppDate,TimeSlot,Status) OUTPUT inserted.AppID VALUES(?,?,DATEADD(day,?,CONVERT(date,GETDATE())),'09:30',?)",
                    doctor,patient,k-1,states[k]);
        }
        mvc.perform(post(url).with(staff).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(url).with(receptionist).with(csrf())).andExpect(flash().attributeExists("success"));
        for (int k=0;k<ids.length;k++)
            assertThat(db.queryForObject("SELECT Status FROM dbo.Appointments WHERE AppID=?",String.class,ids[k]))
                .isEqualTo(k==1 || k==2?"Confirmed":states[k]);
        mvc.perform(post(url).with(receptionist).with(csrf())).andExpect(flash().attributeExists("info"));
    }

    @Test void multipleOrdersKeepIndividualNotesAndChargeOnce() throws Exception {
        int next=number("INSERT dbo.MedicalServices(ServiceName,BasePrice) OUTPUT inserted.ServiceID VALUES(?,70000)",name+" B");
        mvc.perform(action("AddRecordService").param("ServiceId",""+next,""+service)
                .param("Note_"+service,"Lần 1").param("Note_"+next,"Lần 2"))
                .andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT COUNT(*) FROM dbo.RecordServices WHERE RecordID=? AND ServiceID=? AND ResultValue=?",record,service,"Lần 1")).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.RecordServices WHERE RecordID=? AND ServiceID=? AND ResultValue=?",record,next,"Lần 2")).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.Invoices WHERE RecordID=?",record)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.InvoiceDetails d JOIN dbo.Invoices i ON d.InvoiceID=i.InvoiceID WHERE i.RecordID=?",record)).isEqualTo(3);
        assertThat(amount()).isEqualTo(320000);
        mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+record))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Đã chỉ định · Chờ thực hiện")));
        mvc.perform(action("AddRecordService").param("ServiceId",""+next,""+service)).andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM dbo.RecordServices WHERE RecordID=?",record)).isEqualTo(2);
        assertThat(amount()).isEqualTo(320000);
        int rs=number("SELECT RS_ID FROM dbo.RecordServices WHERE RecordID=? AND ServiceID=?",record,next);
        mvc.perform(action("DeleteRecordService").param("rsId",""+rs)).andExpect(flash().attributeExists("success"));
        assertThat(amount()).isEqualTo(250000);
        mvc.perform(action("ConfirmRecordServices")).andExpect(flash().attributeExists("success"));
        mvc.perform(action("AddRecordService").param("ServiceId",""+next)).andExpect(flash().attributeExists("error"));
        assertThat(amount()).isEqualTo(250000);
        assertThat(number("SELECT COUNT(*) FROM dbo.RecordServices WHERE RecordID=?",record)).isOne();
    }

    @Test void rejectEmptyRepeatedUnknownOrAlreadyPendingSelectionAsAWhole() throws Exception {
        mvc.perform(action("AddRecordService")).andExpect(flash().attributeExists("error"));
        mvc.perform(action("AddRecordService").param("ServiceId",""+service,""+service)).andExpect(flash().attributeExists("error"));
        mvc.perform(action("AddRecordService").param("ServiceId",""+service,"-1")).andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM dbo.RecordServices WHERE RecordID=?",record)).isZero();
        assertThat(number("SELECT COUNT(*) FROM dbo.Invoices WHERE RecordID=?",record)).isZero();
        addOrder();
        int next=number("INSERT dbo.MedicalServices(ServiceName,BasePrice) OUTPUT inserted.ServiceID VALUES(?,70000)",name+" B");
        var page = mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+record))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var modal = org.jsoup.Jsoup.parse(page).selectFirst("#modalRecordService");
        assertThat(modal.select("input[name=ServiceId][value="+service+"][disabled]").size()).isOne();
        assertThat(modal.select("input[name=ServiceId][value="+next+"]:not([disabled])").size()).isOne();
        assertThat(modal.select("textarea[name=Note_"+next+"]").size()).isOne();
        mvc.perform(action("AddRecordService").param("ServiceId",""+next,""+service)).andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM dbo.RecordServices WHERE RecordID=?",record)).isOne();
        assertThat(amount()).isEqualTo(250000);
    }

    @Test void replaceUnstartedOrderThenEditNoteWithoutDuplicatingCharge() throws Exception {
        addOrder();
        int rs=number("SELECT RS_ID FROM dbo.RecordServices WHERE RecordID=?",record);
        int next=number("INSERT dbo.MedicalServices(ServiceName,BasePrice) OUTPUT inserted.ServiceID VALUES(?,70000)",name+" B");
        for(String note:new String[]{"A","B"}) {
            mvc.perform(action("EditRecordService").param("rsId",""+rs).param("ServiceId",""+next).param("Note",note))
                .andExpect(flash().attributeExists("success"));
            assertThat(amount()).isEqualTo(220000);
            assertThat(number("SELECT COUNT(*) FROM dbo.RecordServices WHERE RS_ID=? AND ServiceID=? AND ResultValue=?",rs,next,note)).isOne();
            assertThat(number("SELECT COUNT(*) FROM dbo.InvoiceDetails d JOIN dbo.Invoices i ON d.InvoiceID=i.InvoiceID WHERE i.RecordID=? AND d.ItemType=N'Dịch vụ'",record)).isOne();
        }
        mvc.perform(action("ConfirmRecordServices")).andExpect(flash().attributeExists("success"));
        mvc.perform(action("EditRecordService").param("rsId",""+rs).param("ServiceId",""+service)).andExpect(flash().attributeExists("error"));
        assertThat(amount()).isEqualTo(220000);
    }

    @Test void arrivedPatientsCannotBeMarkedLateOrCancelledFromQueue() throws Exception {
        int id=number("INSERT dbo.Appointments(DoctorID,PatientID,AppDate,TimeSlot,Status,Reason) OUTPUT inserted.AppID VALUES(?,?,GETDATE(),'00:00','CheckedIn',?)",doctor,patient,name);
        var page=mvc.perform(get(BASE+"Index").with(staff)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var queue=org.jsoup.Jsoup.parse(page);
        assertThat(queue.text()).contains(name);
        assertThat(queue.select("form[action$=/CancelAppointment] input[name=id][value="+id+"]")).isEmpty();
        for(String state:java.util.List.of("CheckedIn","Đã tiếp nhận","Hoàn thành","DaHuy","Đã hủy","Canceled","Huy")){
            db.update("UPDATE dbo.Appointments SET Status=? WHERE AppID=?",state,id);
            mvc.perform(post(BASE+"CancelAppointment").with(staff).with(csrf()).param("id",""+id))
               .andExpect(flash().attributeExists("error"));
            assertThat(db.queryForObject("SELECT Status FROM dbo.Appointments WHERE AppID=?",String.class,id)).isEqualTo(state);
        }
    }

    @Test void doctorCanOnlyCancelOwnOpenAppointmentOnce() throws Exception {
        int booking=number("INSERT dbo.Appointments(DoctorID,PatientID,AppDate,TimeSlot,Status,Notes) OUTPUT inserted.AppID VALUES(?,?,GETDATE(),'08:00','Confirmed',N'Đã gọi')",doctor,patient);
        String url=BASE+"CancelAppointment";
        mvc.perform(post(url).with(asDoctor(doctor+100)).with(csrf()).param("id",""+booking))
            .andExpect(flash().attributeExists("error"));
        assertThat(db.queryForObject("SELECT Status FROM dbo.Appointments WHERE AppID=?",String.class,booking)).isEqualTo("Confirmed");
        for(String result:new String[]{"success","error"})
            mvc.perform(post(url).with(staff).with(csrf()).param("id",""+booking).param("reason","Trễ hẹn"))
                .andExpect(flash().attributeExists(result));
        assertThat(number("SELECT COUNT(*) FROM dbo.Appointments WHERE AppID=? AND Status='Cancelled' AND Notes=N'Đã gọi | Trễ hẹn'",booking)).isOne();
    }

    private int amount() {return number("SELECT CONVERT(int,PatientAmount) FROM dbo.Invoices WHERE RecordID=?",record);}
    private RequestPostProcessor portal(Workspace role, Integer employeeId, Integer patientId) {
        var principal = new HospitalPrincipal(1,employeeId,patientId,name,role);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(principal,null,
                AuthorityUtils.createAuthorityList("ROLE_"+role.name())));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"New","Mới","Đang chờ"})
    void relativeAppointmentNotificationsFollowReceptionDecisions(String initial) throws Exception {
        int relative = number("INSERT dbo.Patients(FullName,DOB,Gender,CreatedByPatientId) OUTPUT inserted.PatientID VALUES(?,'19800101',1,?)",name+" B",patient);
        int booking = number("INSERT dbo.Appointments(DoctorID,PatientID,AppDate,TimeSlot,Status) OUTPUT inserted.AppID VALUES(?,?,DATEADD(day,2,GETDATE()),'09:00',?)",doctor,relative,initial);
        var owner = portal(Workspace.PATIENT,null,patient);
        var desk = portal(Workspace.RECEPTION,doctor,null);
        var view = get("/Profile/Index").with(owner).param("patientId",String.valueOf(relative));
        var notifications = get("/Profile/GetNotifications").with(owner);
        mvc.perform(view).andExpect(content().string(containsString("Chờ xác nhận")));
        mvc.perform(notifications).andExpect(jsonPath("$.data[?(@.appointmentId == "+booking+")]").isEmpty());
        mvc.perform(post("/Admin/ReceptionWorkspace/UpdateStatus").with(desk).with(csrf())
                .param("id",String.valueOf(booking)).param("status","Confirmed")).andExpect(flash().attributeExists("success"));
        mvc.perform(notifications).andExpect(jsonPath("$.data[0].patientId").value(relative));
        entityManager.clear(); // Simulate a new request after reception updated the row via JDBC.
        mvc.perform(view).andExpect(content().string(containsString("Đã xác nhận (Đến thẳng phòng khám)")));
        mvc.perform(post("/Admin/ReceptionWorkspace/CancelAppointment").with(desk).with(csrf())
                .param("id",String.valueOf(booking))).andExpect(flash().attributeExists("success"));
        mvc.perform(notifications).andExpect(jsonPath("$.data[?(@.appointmentId == "+booking+")]").isEmpty());
        entityManager.clear(); // Simulate a new request after reception updated the row via JDBC.
        mvc.perform(view).andExpect(content().string(containsString("Đã hủy")));
    }

    @Test void receptionCancellationReleasesExactlyOneBookingSlot() throws Exception {
        var day = java.time.LocalDate.now().plusDays(2);
        int last = 0;
        for (int i = 0; i < 15; i++) {
            int person = number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",name+i);
            last = number("INSERT dbo.Appointments(DoctorID,PatientID,AppDate,TimeSlot,Status) OUTPUT inserted.AppID VALUES(?,?,?,'08:00','Confirmed')",
                    doctor,person,day);
        }
        var booking = post("/Booking/Index").with(portal(Workspace.PATIENT,null,patient)).with(csrf())
                .param("BookingType","self").param("DoctorId",String.valueOf(doctor))
                .param("AppDate",day.toString()).param("TimeSlot","08:00");
        mvc.perform(booking).andExpect(model().attribute("formError",containsString("15 người")));
        mvc.perform(post("/Admin/ReceptionWorkspace/CancelAppointment").with(portal(Workspace.RECEPTION,doctor,null))
                        .with(csrf()).param("id",String.valueOf(last)))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(booking).andExpect(redirectedUrl("/Booking/Index"));
        mvc.perform(booking).andExpect(model().attribute("formError",containsString("15 người")));
        assertThat(number("SELECT COUNT(*) FROM dbo.Appointments WHERE DoctorID=? AND AppDate=? AND TimeSlot='08:00' AND Status='ChoXacNhan'",doctor,day)).isOne();
    }

    @Test void outpatientLabOrderFromConsultationThroughPaymentAndPatientPortal() throws Exception {
        String labDesk = "/Admin/LabWorkspace/";
        var lab = portal(Workspace.LAB,doctor,null);
        var cashier = portal(Workspace.CASHIER,doctor,null);
        var owner = portal(Workspace.PATIENT,null,patient);
        addOrder();
        int order = number("SELECT RS_ID FROM dbo.RecordServices WHERE RecordID=?",record);
        int invoice = number("SELECT InvoiceID FROM dbo.Invoices WHERE RecordID=?",record);
        mvc.perform(action("ConfirmRecordServices")).andExpect(flash().attributeExists("success"));
        mvc.perform(post(labDesk+"AcceptRequest").with(lab).with(csrf()).param("rsId",""+order))
                .andExpect(flash().attribute("error",containsString("Bệnh nhân cần đóng phí")));
        mvc.perform(post(labDesk+"AcceptRequest").with(lab).with(csrf()).param("rsId","-1"))
                .andExpect(flash().attribute("error","Không tìm thấy phiếu yêu cầu."));
        var collect = post("/Admin/CashierWorkspace/ProcessPayment").with(cashier).with(csrf())
                .param("invoiceId",""+invoice).param("paymentMethod","Tiền mặt");
        mvc.perform(collect).andExpect(flash().attributeExists("success"));
        mvc.perform(collect).andExpect(flash().attributeExists("error"));
        assertThat(amount()).isEqualTo(250000);
        mvc.perform(post(labDesk+"AcceptRequest").with(lab).with(csrf()).param("rsId",""+order))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(post(labDesk+"AcceptRequest").with(lab).with(csrf()).param("rsId",""+order))
                .andExpect(flash().attribute("error","Phiếu không còn chờ thực hiện."));
        String result = "Kết quả kiểm thử " + name;
        String first = "/assets/scan.jpg?frames=1,2";
        String second = "/assets/report.png";
        mvc.perform(post(labDesk+"SubmitResult").with(lab).with(csrf()).param("rsId",""+order)
                        .param("resultValue",result).param("resultImages",first+", "+second))
                .andExpect(flash().attribute("success","Đã trả kết quả cho phiếu #"+order+" thành công!"));
        mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+record))
                .andExpect(content().string(containsString(result)))
                .andExpect(content().string(containsString("href=\""+first+"\"")));
        String details = "/Profile/RecordDetails/"+record;
        mvc.perform(get(details).with(owner)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Đã có kết quả")))
                .andExpect(content().string(containsString(result)))
                .andExpect(content().string(containsString("src=\""+first+"\"")))
                .andExpect(content().string(containsString("src=\""+second+"\"")));
        int outsider = number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",name+"2");
        mvc.perform(get(details).with(portal(Workspace.PATIENT,null,outsider))).andExpect(status().isForbidden());
    }

    @Test void completedLabResultRetainsIndividualImageLinksAndLegacyText() throws Exception {
        addOrder();
        db.update("UPDATE dbo.RecordServices SET Status='HoanThanh', ResultImages=? WHERE RecordID=?",
                "/assets/scan.jpg?frame=1,2, /assets/report.png",record);
        mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+record))
                .andExpect(status().isOk()).andExpect(content().string(containsString("href=\"/assets/scan.jpg?frame=1,2\"")))
                .andExpect(content().string(containsString("href=\"/assets/report.png\"")));
        db.update("UPDATE dbo.RecordServices SET ResultImages=? WHERE RecordID=?","Mã phim cũ",record);
        mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+record))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Mã phim cũ")));
    }

    @Test void retractLastUnpaidLabKeepsConsultationFee() throws Exception {
        addOrder();
        int rs=number("SELECT RS_ID FROM dbo.RecordServices WHERE RecordID=?",record);
        assertThat(amount()).isEqualTo(250000);
        int invoice=number("SELECT InvoiceID FROM dbo.Invoices WHERE RecordID=?",record);
        mvc.perform(action("ConfirmRecordServices")).andExpect(flash().attributeExists("success"));
        mvc.perform(get("/Admin/CashierWorkspace/PrintInvoice/"+invoice).with(staff)).andExpect(content().string(containsString("Phiếu báo thu")));
        mvc.perform(action("DeleteRecordService").param("rsId",""+rs)).andExpect(flash().attributeExists("error"));
        mvc.perform(action("UnlockRecordServices")).andExpect(flash().attributeExists("success"));
        mvc.perform(action("DeleteRecordService").param("rsId",""+rs)).andExpect(flash().attributeExists("success"));
        assertThat(amount()).isEqualTo(150000);
        mvc.perform(action("SaveRecord").param("RecordType","Khám ngoại trú").param("Diagnosis",name).param("Temperature","37.2")).andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT Status FROM dbo.Invoices WHERE RecordID=?",String.class,record)).isEqualTo("ChuaThanhToan");
        assertThat(number("SELECT COUNT(*) FROM dbo.InvoiceDetails d JOIN dbo.Invoices i ON i.InvoiceID=d.InvoiceID WHERE i.RecordID=?",record)).isOne();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"DaThanhToan","Đã thanh toán","Paid","Hoàn thành","Completed"})
    void paidPendingLabStaysOnInvoiceWhenDoctorAttemptsRetraction(String paidStatus) throws Exception {
        addOrder();
        int order=number("SELECT RS_ID FROM dbo.RecordServices WHERE RecordID=?",record);
        db.update("UPDATE dbo.Invoices SET Status=? WHERE RecordID=?",paidStatus,record);

        mvc.perform(action("DeleteRecordService").param("rsId",String.valueOf(order)))
                .andExpect(flash().attribute("error",containsString("quầy Thu ngân")));
        assertThat(number("SELECT COUNT(*) FROM dbo.RecordServices WHERE RS_ID=?",order)).isOne();
        assertThat(number("SELECT COUNT(*) FROM dbo.InvoiceDetails d JOIN dbo.Invoices i ON i.InvoiceID=d.InvoiceID WHERE i.RecordID=? AND d.ItemType=N'Dịch vụ' AND d.ItemID=?",record,service)).isOne();
        assertThat(amount()).isEqualTo(250000);
        assertThat(db.queryForObject("SELECT Status FROM dbo.Invoices WHERE RecordID=?",String.class,record)).isEqualTo(paidStatus);

        var lab = portal(Workspace.LAB,doctor,null);
        String desk = "/Admin/LabWorkspace/";
        mvc.perform(get(desk+"Index").with(lab))
                .andExpect(status().isOk())
                .andExpect(model().attribute("pendingRequests",org.hamcrest.Matchers.hasItem(
                        org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.hasEntry("id",order),
                                org.hamcrest.Matchers.hasEntry("paid",1)))));
        mvc.perform(post(desk+"AcceptRequest").with(lab).with(csrf()).param("rsId",String.valueOf(order)))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(get(desk+"PrintResult/"+order).with(lab)).andExpect(status().isOk());
        assertThat(db.queryForObject("SELECT Status FROM dbo.RecordServices WHERE RS_ID=?",String.class,order)).isEqualTo("DangThucHien");
        assertThat(amount()).isEqualTo(250000);
    }

    @Test void locksPaidAndStartedOrdersAndScopesVisits() throws Exception {
        addOrder();
        int rs=number("SELECT RS_ID FROM dbo.RecordServices WHERE RecordID=?",record);
        int invoice=number("SELECT InvoiceID FROM dbo.Invoices WHERE RecordID=?",record);
        db.update("UPDATE dbo.RecordServices SET Status='DangThucHien' WHERE RS_ID=?",rs);
        mvc.perform(action("DeleteRecordService").param("rsId",""+rs)).andExpect(flash().attributeExists("error"));
        mvc.perform(action("ConfirmRecordServices")).andExpect(flash().attributeExists("success"));
        mvc.perform(post(BASE+"ConfirmBankTransferPayment").with(staff).with(csrf()).param("invoiceId",""+invoice)).andExpect(jsonPath("$.success").value(true));
        mvc.perform(action("UnlockRecordServices")).andExpect(flash().attributeExists("error"));
        mvc.perform(get(BASE+"CheckPaymentStatus").with(staff).param("invoiceId",""+invoice)).andExpect(jsonPath("$.isPaid").value(true));
        mvc.perform(get(BASE+"PrintRequisition").with(staff).param("recordId",""+record)).andExpect(content().string(containsString(name)));
        mvc.perform(get(BASE+"PrintAdmissionSlip").with(staff).param("recordId",""+record)).andExpect(content().string(containsString(name)));
        mvc.perform(get(BASE+"Examine").with(asDoctor(doctor+1)).param("recordId",""+record)).andExpect(status().isNotFound());
        mvc.perform(get(BASE+"CheckPaymentStatus").with(asDoctor(doctor+1)).param("invoiceId",""+invoice)).andExpect(status().isNotFound());
        db.update("UPDATE dbo.RecordServices SET Status=N'Đã có kết quả',ResultValue=?,ResultImages='/image.jpg' WHERE RS_ID=?",name,rs);
        mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+record)).andExpect(content().string(containsString("/image.jpg")));
        mvc.perform(get(BASE+"Index").with(staff)).andExpect(content().string(containsString(name)));
    }

    @Test void prescriptionFeesFollowCreateEditRemoveAndProtectOtherDoctors() throws Exception {
        int med=number("INSERT dbo.Medicines(MedicineName,Price,StockQuantity) OUTPUT inserted.MedicineID VALUES(?,10000,40)",name);
        mvc.perform(action("AddPrescription").param("MedicineIds[]",""+med).param("Quantities[]","2").param("Dosages[]","mẫu")).andExpect(flash().attributeExists("success"));
        int rx=number("SELECT PrescriptionID FROM dbo.Prescriptions WHERE RecordID=?",record);
        assertThat(amount()).isEqualTo(170000);
        mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+record)).andExpect(content().string(containsString("data-details=")));
        mvc.perform(action("EditPrescription").param("PrescriptionId",""+rx).param("MedicineIds[]",""+med).param("Quantities[]","3").param("Dosages[]","mẫu")).andExpect(flash().attributeExists("success"));
        assertThat(amount()).isEqualTo(180000);
        mvc.perform(get("/Admin/PharmacyWorkspace/PrintPrescription/"+rx).with(staff)).andExpect(status().isOk());
        mvc.perform(get("/Admin/PharmacyWorkspace/PrintPrescription/"+rx).with(asDoctor(doctor+1))).andExpect(status().isNotFound());
        mvc.perform(action("DeletePrescription").param("id",""+rx)).andExpect(flash().attributeExists("success"));
        assertThat(amount()).isEqualTo(150000);
    }

    @Test void generatesLocalQrAndAcceptsOnlyMatchingSignedAmounts() throws Exception {
        addOrder();
        mvc.perform(action("ConfirmRecordServices")).andExpect(flash().attributeExists("success"));
        int invoice=number("SELECT InvoiceID FROM dbo.Invoices WHERE RecordID=?",record);
        String body=mvc.perform(get(BASE+"GenerateVnpayQrCode").with(staff).param("invoiceId",""+invoice))
                .andExpect(jsonPath("$.success").value(true)).andExpect(jsonPath("$.image").value(org.hamcrest.Matchers.startsWith("data:image/png;base64,")))
                .andReturn().getResponse().getContentAsString();
        var json=tools.jackson.databind.json.JsonMapper.builder().build().readTree(body);
        String url=json.get("paymentUrl").asString();
        byte[] png=java.util.Base64.getDecoder().decode(json.get("image").asString().split(",",2)[1]);
        var img=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
        int w=img.getWidth(), h=img.getHeight();
        var pixels=new com.google.zxing.RGBLuminanceSource(w,h,img.getRGB(0,0,w,h,null,0,w));
        var bitmap=new com.google.zxing.BinaryBitmap(new com.google.zxing.common.HybridBinarizer(pixels));
        assertThat(new com.google.zxing.MultiFormatReader().decode(bitmap).getText()).isEqualTo(url);
        var fields=org.springframework.web.util.UriComponentsBuilder.fromUriString(url).build().getQueryParams();
        var callback=new java.util.TreeMap<String,String>();
        callback.put("vnp_TxnRef",fields.getFirst("vnp_TxnRef"));callback.put("vnp_TmnCode","TESTONLY");
        callback.put("vnp_ResponseCode","00");callback.put("vnp_TransactionStatus","00");callback.put("vnp_Amount","25000000");
        String query=callback.entrySet().stream().map(e->e.getKey()+"="+e.getValue()).collect(java.util.stream.Collectors.joining("&"));
        var hmac=javax.crypto.Mac.getInstance("HmacSHA512");
        hmac.init(new javax.crypto.spec.SecretKeySpec("integration-test-only".getBytes(java.nio.charset.StandardCharsets.UTF_8),"HmacSHA512"));
        var signed=get("/Admin/CashierWorkspace/PaymentNotificationVnpay");
        callback.forEach(signed::param);
        mvc.perform(signed).andExpect(jsonPath("$.RspCode").value("97"));
        signed.param("vnp_SecureHash",java.util.HexFormat.of().formatHex(hmac.doFinal(query.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        mvc.perform(signed).andExpect(jsonPath("$.RspCode").value("00"));
        mvc.perform(signed).andExpect(jsonPath("$.RspCode").value("02"));
        mvc.perform(get("/Admin/CashierWorkspace/PrintInvoice/"+invoice).with(staff)).andExpect(content().string(containsString("Biên lai thu tiền")));
        mvc.perform(get("/Admin/DoctorSchedule/Personal").with(staff)).andExpect(status().isOk());
    }

    @Test void persistsAdmissionHistoryVitalsAndDepartmentOnPrintout() throws Exception {
        if(number("SELECT COUNT(*) FROM dbo.DeptTypes WHERE DeptTypeID=1")==0) {
            db.execute("SET IDENTITY_INSERT dbo.DeptTypes ON");
            try {db.update("INSERT dbo.DeptTypes(DeptTypeID,DeptTypeName) VALUES(1,N'Lâm sàng')");}
            finally {db.execute("SET IDENTITY_INSERT dbo.DeptTypes OFF");}
        }
        db.update("UPDATE dbo.Departments SET DeptTypeID=1 WHERE DeptID=?",dept);
        mvc.perform(action("UpdatePatientHistory").param("PatientId",""+patient).param("PersonalMedicalHistory","Tiền sử kiểm thử"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(action("SaveRecord").param("RecordType","Nhập viện").param("TargetDeptId",""+dept).param("AdmissionNotes","Lý do nhập viện thử")
                .param("BloodPressure","120/80").param("PulseRate","70").param("SpO2","98").param("Weight","60,5").param("Temperature","37.2")).andExpect(flash().attributeExists("success"));
        mvc.perform(get(BASE+"Examine").with(staff).param("recordId",""+record)).andExpect(content().string(containsString("Tiền sử kiểm thử")));
        mvc.perform(get(BASE+"PrintAdmissionSlip").with(staff).param("recordId",""+record)).andExpect(content().string(containsString("Lý do nhập viện thử")));
        assertThat(number("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE RecordID=? AND TargetDeptId=? AND PulseRate=70 AND Weight=60.5 AND Temperature=37.2",record,dept)).isOne();
        mvc.perform(action("SaveRecord").param("Weight","không hợp lệ")).andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE RecordID=? AND PulseRate=70 AND Weight=60.5",record)).isOne();
        mvc.perform(action("SaveRecord").param("RecordType","Tái khám")).andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE RecordID=? AND TargetDeptId IS NULL AND AdmissionNotes IS NULL",record)).isOne();
        mvc.perform(get(BASE+"Examine").with(staff).param("appId",""+app)).andExpect(status().isOk());
        assertThat(number("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE AppointmentID=?",app)).isOne();
    }

    private MockHttpServletRequestBuilder editOwner(int id,int owner) {
        return post("/Admin/MedicalRecord/Edit/"+id).with(staff).with(csrf())
                .param("RecordId",""+id).param("PatientId",""+owner).param("DoctorId",""+doctor)
                .param("VisitDate","2026-10-12").param("Symptoms","Sau khám").param("Diagnosis",name);
    }

    @Test void billedRecordRejectsReassignmentButAcceptsClinicalEdits() throws Exception {
        int other=number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",name+" B");
        int id=number("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)",patient,doctor);
        db.update("INSERT dbo.Invoices(PatientID,RecordID,Status,TotalAmount) VALUES(?,?,'Paid',250000)",patient,id);
        mvc.perform(editOwner(id,other)).andExpect(status().isOk())
                .andExpect(model().attribute("error","Không thể đổi bệnh nhân của bệnh án đã có hóa đơn."));
        assertThat(number("SELECT PatientID FROM dbo.MedicalRecords WHERE RecordID=?",id)).isEqualTo(patient);
        assertThat(number("SELECT PatientID FROM dbo.Invoices WHERE RecordID=?",id)).isEqualTo(patient);
        mvc.perform(editOwner(id,patient)).andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE RecordID=? AND PatientID=? AND Diagnosis=?",id,patient,name)).isOne();
    }

    @Test void unbilledRecordWithoutAppointmentCanStillBeCorrected() throws Exception {
        int other=number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",name+" B");
        int id=number("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)",patient,doctor);
        mvc.perform(editOwner(id,other)).andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT PatientID FROM dbo.MedicalRecords WHERE RecordID=?",id)).isEqualTo(other);
    }

    @Test void manageMedicalRecordsThroughOriginalMvcForms() throws Exception {
        String path="/Admin/MedicalRecord/";
        mvc.perform(get(path+"Create").with(staff)).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"BloodPressure\"")));
        mvc.perform(post(path+"Create").with(staff).with(csrf()).param("PatientId",""+patient).param("DoctorId",""+doctor)
                .param("VisitDate","2026-10-12").param("Symptoms","Dữ liệu thử").param("Diagnosis",name).param("BloodPressure","120/80")
                .param("PulseRate","80").param("SpO2","98")).andExpect(flash().attributeExists("success"));
        int saved=number("SELECT RecordID FROM dbo.MedicalRecords WHERE PatientID=? AND Diagnosis=?",patient,name);
        mvc.perform(get(path+"Index").with(staff).param("searchString",name)).andExpect(status().isOk())
                .andExpect(content().string(containsString("120/80")));
        mvc.perform(get(path+"Details/"+saved).with(staff)).andExpect(status().isOk())
                .andExpect(content().string(containsString("12/10/2026")));
        mvc.perform(get(path+"Edit/"+saved).with(asDoctor(doctor+1))).andExpect(status().isNotFound());
        mvc.perform(get(path+"Edit/"+saved).with(staff)).andExpect(status().isOk()).andExpect(content().string(containsString("2026-10-12")));
        db.update("UPDATE dbo.MedicalRecords SET VitalSigns=N'Test legacy',TriageLevel=3 WHERE RecordID=?",saved);
        mvc.perform(post(path+"Edit").with(staff).with(csrf()).param("RecordId",""+saved).param("PatientId",""+patient).param("DoctorId",""+doctor)
                .param("VisitDate","2026-10-12").param("Symptoms","Sau khám").param("Diagnosis",name).param("Notes","Mẫu"))
                .andExpect(flash().attributeExists("success"));
        assertThat(number("SELECT TriageLevel FROM dbo.MedicalRecords WHERE RecordID=? AND VitalSigns=N'Test legacy'",saved)).isEqualTo(3);
        mvc.perform(get(path+"Delete/"+saved).with(staff)).andExpect(status().isOk());
        mvc.perform(post(path+"Delete").with(staff).with(csrf()).param("RecordId",""+saved)).andExpect(flash().attributeExists("success"));
        mvc.perform(get(path+"Details/"+saved).with(staff)).andExpect(status().isNotFound());
        addOrder();
        mvc.perform(post(path+"Delete/"+record).with(staff).with(csrf())).andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE RecordID=?",record)).isOne();
    }
}
