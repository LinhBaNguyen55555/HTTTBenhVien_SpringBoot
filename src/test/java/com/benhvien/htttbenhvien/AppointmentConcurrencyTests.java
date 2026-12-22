package com.benhvien.htttbenhvien;

import com.benhvien.htttbenhvien.service.PatientBookingService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource("classpath:hospital-test.properties")
class AppointmentConcurrencyTests {
    @Autowired PatientBookingService bookings;
    @Autowired JdbcTemplate db;
    @Autowired PlatformTransactionManager manager;
    private final LocalDate date = LocalDate.now().plusDays(5);
    private int department, doctor, patient, relative, schedule;

    @BeforeEach
    void testDatabaseOnly() {
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
    }

    private int number(String sql, Object... args) {
        return db.queryForObject(sql,Integer.class,args);
    }

    @Test
    void twoClicksCreateOnlyOneVisit() throws Exception {
        race(true, 10, "đã có lịch");
    }

    @Test
    void twoPatientsCannotBothTakeTheLastPlace() throws Exception {
        race(false, 1, "đủ số lượt");
    }

    private void race(boolean samePatient, int capacity, String rejection) throws Exception {
        var tx = new TransactionTemplate(manager);
        String label = "Booking-" + UUID.randomUUID().toString().substring(0,8);
        // Independent requests need committed fixtures. Remove only the IDs created by this test.
        tx.executeWithoutResult(status -> {
            department = number("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",label);
            doctor = number("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",label,department);
            patient = number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19900101',1)",label);
            relative = number("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19920101',0)",label+"-2");
            schedule = number("""
                    INSERT dbo.DoctorSchedules(DoctorID,WorkDate,ShiftType,IsAvailable,MaxAppointments)
                    OUTPUT inserted.ScheduleID VALUES(?,?,N'Sáng',1,?)
                    """,doctor,date,capacity);
        });
        try (var workers = Executors.newFixedThreadPool(2)) {
            var barrier = new CyclicBarrier(2);
            var first = workers.submit(request(barrier,patient,"08:00"));
            var second = workers.submit(request(barrier,samePatient ? patient : relative,samePatient ? "08:00" : "09:00"));
            var results = List.of(first.get(25, TimeUnit.SECONDS),second.get(25,TimeUnit.SECONDS));
            assertThat(results).containsOnlyOnce("saved").anyMatch(message -> message.contains(rejection));
            assertThat(number("SELECT COUNT(*) FROM dbo.Appointments WHERE DoctorID=?",doctor)).isOne();
            assertThat(number("SELECT COUNT(*) FROM dbo.Patients WHERE PatientID IN (?,?) AND Address IS NOT NULL",
                    patient,relative)).isOne();
        } finally {
            tx.executeWithoutResult(status -> {
                db.update("DELETE dbo.Appointments WHERE DoctorID=? AND PatientID IN (?,?)",doctor,patient,relative);
                db.update("DELETE dbo.DoctorSchedules WHERE ScheduleID=? AND DoctorID=?",schedule,doctor);
                db.update("DELETE dbo.Patients WHERE PatientID IN (?,?)",patient,relative);
                db.update("DELETE dbo.Employees WHERE EmpID=?",doctor);
                db.update("DELETE dbo.Departments WHERE DeptID=?",department);
            });
        }
    }

    private Callable<String> request(CyclicBarrier ready, int id, String time) {
        return () -> {
            ready.await(10,TimeUnit.SECONDS);
            try {
                bookings.book(id,Map.of("DoctorId",""+doctor,"AppDate",date.toString(),
                        "TimeSlot",time,"Patient.Address","Vinh"));
                return "saved";
            } catch (IllegalArgumentException ex) {
                return ex.getMessage();
            }
        };
    }
}
