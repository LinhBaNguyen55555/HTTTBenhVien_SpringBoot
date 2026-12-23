package com.benhvien.htttbenhvien;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties="GEMINI_API_KEY=")
@AutoConfigureMockMvc
@TestPropertySource("classpath:hospital-test.properties")
@Transactional
class OutpatientJourneyTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired jakarta.persistence.EntityManager em;
    String sample=UUID.randomUUID().toString().substring(0,8);

    @BeforeEach void requireTestDb() {
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
    }

    private int number(String sql,Object... args) {
        return db.queryForObject(sql,Integer.class,args);
    }

    private MockHttpSession login(String username, Workspace role) throws Exception {
        boolean patient=role==Workspace.PATIENT;
        var result=mvc.perform(post("/login").with(csrf()).param("portal",patient?"patient":"staff")
                        .param("username",username).param("password",sample))
                .andExpect(redirectedUrl(patient?"/Home/Index":role.getPath())).andReturn();
        return (MockHttpSession)result.getRequest().getSession(false);
    }

    private MockHttpSession staff(int dept,int doctor,String roleName,Workspace role) throws Exception {
        int employee=role==Workspace.DOCTOR?doctor:number(
                "INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,?)",dept,sample+roleName,roleName);
        String username=sample+role.name();
        db.update("INSERT dbo.Accounts(EmpID,Username,Password,RoleName,IsActive) VALUES(?,?,?,?,1)",
                employee,username,new BCryptPasswordEncoder().encode(sample),roleName);
        return login(username,role);
    }

    @Test void patientBookingThroughDispensingAndHistory() throws Exception {
        String phone="08"+String.format("%08d",Integer.toUnsignedLong(sample.hashCode())%100000000);
        String code="T"+sample.substring(0,6);
        db.update("INSERT dbo.ICD_Dictionary(ICD_Code,DiseaseName,IsActive) VALUES(?,?,1)",code,"Tên thử "+sample);
        int clinical=number("INSERT dbo.DeptTypes(DeptTypeName) OUTPUT inserted.DeptTypeID VALUES(N'Lâm sàng')");
        int dept=number("INSERT dbo.Departments(DeptName,DeptTypeID) OUTPUT inserted.DeptID VALUES(?,?)",sample,clinical);
        int doctor=number("INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",dept,sample);
        number("INSERT dbo.MedicalServices(ServiceName,BasePrice) OUTPUT inserted.ServiceID VALUES(?,100000)",sample);
        int drug=number("INSERT dbo.Medicines(MedicineName,Price,StockQuantity,Unit) OUTPUT inserted.MedicineID VALUES(?,15000,9,N'viên')","Thuốc "+sample);
        var tomorrow=LocalDate.now().plusDays(1);
        int shift=number("INSERT dbo.DoctorSchedules(DoctorID,WorkDate,ShiftType,IsAvailable) OUTPUT inserted.ScheduleID VALUES(?,?,N'Sáng',1)",doctor,tomorrow);
        mvc.perform(post("/Account/Register").with(csrf()).param("FullName",sample).param("PhoneNumber",phone)
                .param("Dob","1995-01-01").param("Gender","true")
                .param("Password",sample).param("ConfirmPassword",sample)).andExpect(redirectedUrl("/Account/Login"));
        int person=number("SELECT PatientID FROM dbo.PatientAccounts WHERE PhoneNumber=?",phone);
        var patient=login(phone,Workspace.PATIENT);
        var reception=staff(dept,doctor,"LeTan",Workspace.RECEPTION);
        var clinician=staff(dept,doctor,"BacSi",Workspace.DOCTOR);
        var cashier=staff(dept,doctor,"ThuNgan",Workspace.CASHIER);
        var pharmacist=staff(dept,doctor,"DuocSi",Workspace.PHARMACY);
        mvc.perform(get("/Booking/Index").param("doctorId",""+doctor).session(patient)).andExpect(status().isOk())
                .andExpect(content().string(containsString(phone)));
        mvc.perform(post("/Booking/Index").session(patient).with(csrf()).param("BookingType","self")
                .param("AppDate",tomorrow.toString()).param("TimeSlot","08:00").param("DoctorId",""+doctor)
                .param("Reason","Lượt khám "+sample))
                .andExpect(redirectedUrl("/Booking/Index"));
        int app=number("SELECT AppID FROM dbo.Appointments WHERE PatientID=? AND DoctorID=? AND Status='ChoXacNhan'",person,doctor);
        String desk="/Admin/ReceptionWorkspace/";
        mvc.perform(get(desk+"Index").session(reception)).andExpect(content().string(containsString(phone)));
        mvc.perform(post(desk+"UpdateStatus").session(reception).with(csrf()).param("id",""+app).param("status","Confirmed"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(get("/Profile/GetNotifications").session(patient)).andExpect(jsonPath("$.data[0].patientId").value(person));
        // Advance the fixture to the appointment day without touching any status or queue fields.
        db.update("UPDATE dbo.DoctorSchedules SET WorkDate=? WHERE ScheduleID=?",LocalDate.now(),shift);
        db.update("UPDATE dbo.Appointments SET AppDate=? WHERE AppID=?",LocalDate.now(),app);
        for(String result:List.of("success","error"))
            mvc.perform(post(desk+"CheckIn").session(reception).with(csrf()).param("appointmentId",""+app).param("doctorId",""+doctor))
                    .andExpect(flash().attributeExists(result));
        int record=number("SELECT RecordID FROM dbo.MedicalRecords WHERE AppointmentID=? AND PatientID=?",app,person);
        String visit="/Admin/DoctorWorkspace/";
        mvc.perform(get(visit+"Index").session(clinician)).andExpect(content().string(containsString(phone)));
        mvc.perform(get(visit+"Examine").session(clinician).param("appId",""+app)).andExpect(status().isOk());
        assertThat(number("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE AppointmentID=?",app)).isOne();
        mvc.perform(post(visit+"AddPrescription").session(clinician).with(csrf()).param("RecordId",""+record)
                .param("MedicineIds[]",""+drug).param("Quantities[]","3").param("Dosages[]","Mẫu "+sample))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(post(visit+"SaveRecord").session(clinician).with(csrf()).param("RecordId",""+record)
                .param("RecordType","Khám ngoại trú").param("IcdCode",code).param("Diagnosis","Chẩn đoán "+sample).param("Conclusion","Kết luận "+sample))
                .andExpect(flash().attributeExists("success"));
        String exam=mvc.perform(get(visit+"Examine").session(clinician).param("recordId",""+record))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var doctorPage=org.jsoup.Jsoup.parse(exam);
        assertThat(doctorPage.select("#Diagnosis").val()).isEqualTo("Chẩn đoán "+sample);
        assertThat(doctorPage.select("#IcdCode option[selected]").text()).isEqualTo("["+code+"] Tên thử "+sample);
        int invoice=number("SELECT InvoiceID FROM dbo.Invoices WHERE RecordID=? AND Status='ChuaThanhToan' AND PatientAmount=195000",record);
        int rx=number("SELECT PrescriptionID FROM dbo.Prescriptions WHERE RecordID=?",record);
        var cashierPage = mvc.perform(get("/Admin/CashierWorkspace/Index").session(cashier))
                .andExpect(status().isOk()).andReturn().getResponse();
        var paymentButtons = org.jsoup.Jsoup.parse(cashierPage.getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                .select("button[onclick*=openPaymentModal][data-id=" + invoice + "]");
        assertThat(paymentButtons).hasSize(1);
        assertThat(new java.math.BigDecimal(paymentButtons.attr("data-total"))).isEqualByComparingTo("195000");
        mvc.perform(post("/Admin/CashierWorkspace/ProcessPayment").session(cashier).with(csrf())
                .param("invoiceId",""+invoice).param("paymentMethod","Tiền mặt")).andExpect(flash().attributeExists("success"));
        mvc.perform(post("/Admin/CashierWorkspace/ProcessPayment").session(cashier).with(csrf())
                .param("invoiceId",""+invoice).param("paymentMethod","Tiền mặt")).andExpect(flash().attributeExists("error"));
        String pharmacy="/Admin/PharmacyWorkspace/";
        mvc.perform(get(pharmacy+"Index").session(pharmacist)).andExpect(content().string(containsString("Thuốc "+sample)));
        mvc.perform(post(pharmacy+"DispensePrescription").session(pharmacist).with(csrf()).param("prescriptionId",""+rx))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(post(pharmacy+"DispensePrescription").session(pharmacist).with(csrf()).param("prescriptionId",""+rx))
                .andExpect(flash().attributeExists("error"));
        assertThat(number("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",drug)).isEqualTo(6);
        assertThat(number("SELECT COUNT(*) FROM dbo.Invoices WHERE RecordID=? AND Status='DaThanhToan' AND PatientAmount=195000",record)).isOne();
        em.clear();
        mvc.perform(get("/Profile/RecordDetails/"+record).session(patient)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Kết luận "+sample)))
                .andExpect(content().string(containsString(code+" - Tên thử "+sample)))
                .andExpect(content().string(containsString("Thuốc "+sample)))
                .andExpect(content().string(containsString("Đã cấp phát thuốc")));
    }
}
