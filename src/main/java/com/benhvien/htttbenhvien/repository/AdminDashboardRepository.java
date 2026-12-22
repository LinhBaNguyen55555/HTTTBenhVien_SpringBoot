package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.AdminDashboard;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import static com.benhvien.htttbenhvien.repository.RevenueRepository.PAID;
import static com.benhvien.htttbenhvien.repository.RevenueRepository.RECEIVED;

@Repository
@RequiredArgsConstructor
public class AdminDashboardRepository {
    private final JdbcClient db;

    private final RevenueRepository revenue;

    public record DailyCount(LocalDate day, int amount) {}
    public record Count(String label, int amount) {}
    public record Amount(String label, BigDecimal amount) {}

    public AdminDashboard.Stats stats(LocalDate today, boolean includeReceipts) {
        return db.sql("""
                SELECT (SELECT COUNT(*) FROM dbo.Patients) totalPatients,
                       (SELECT COUNT(*) FROM dbo.Employees) totalEmployees,
                       (SELECT COUNT(*) FROM dbo.Appointments WHERE AppDate>=:today AND AppDate<:tomorrow) todayAppointments,
                       (SELECT FORMAT(COALESCE(SUM(%s),0),'N0','vi-VN') %s AND i.PaymentDate>=:first AND i.PaymentDate<:next) monthlyRevenue,
                       (SELECT COUNT(*) FROM dbo.Medicines WHERE StockQuantity BETWEEN 1 AND 20) lowStockMedicine,
                       (SELECT COUNT(*) FROM dbo.Medicines WHERE StockQuantity=0) outOfStock,
                       (SELECT COUNT(*) FROM dbo.Appointments WHERE AppDate>=:today AND AppDate<:tomorrow
                            AND Status IN ('Pending','New',N'Chờ xác nhận',N'Mới',N'Đang chờ','ChoXacNhan')) pendingToday
                """.formatted(RECEIVED, PAID.formatted(revenue.transactions(includeReceipts)))).param("today",today).param("tomorrow",today.plusDays(1)).param("first",today.withDayOfMonth(1))
                .param("next",today.withDayOfMonth(1).plusMonths(1)).query(AdminDashboard.Stats.class).single();
    }

    public List<AdminDashboard.Appointment> recentAppointments() {
        return db.sql("""
                SELECT TOP(5) p.FullName fullName, LEFT(p.FullName,1) initial, p.Phone phone,
                       CONCAT(CONVERT(char(10),a.AppDate,103), ' ', a.TimeSlot) date,a.Status status FROM dbo.Appointments a
                JOIN dbo.Patients p ON p.PatientID=a.PatientID ORDER BY a.CreatedDate DESC,a.AppID DESC
                """).query(AdminDashboard.Appointment.class).list();
    }

    public List<AdminDashboard.Patient> recentPatients() {
        return db.sql("SELECT TOP(5) PatientID patientId,FullName fullName,Phone phone FROM dbo.Patients ORDER BY PatientID DESC").query(AdminDashboard.Patient.class).list();
    }

    public List<AdminDashboard.Invoice> recentInvoices(boolean includeReceipts) {
        return db.sql("""
                SELECT TOP(5) p.FullName fullName,FORMAT(COALESCE(i.TotalAmount,0),'N0','vi-VN') total,i.Status status
                FROM %s i JOIN dbo.Patients p ON p.PatientID=i.PatientID ORDER BY i.PaymentDate DESC,i.InvoiceID DESC
                """.formatted(revenue.transactions(includeReceipts))).query(AdminDashboard.Invoice.class).list();
    }

    public List<DailyCount> dailyAppointments(LocalDate start, LocalDate end) {
        return db.sql("""
                SELECT CAST(AppDate AS date) day, COUNT(*) amount FROM dbo.Appointments WHERE AppDate>=:start AND AppDate<:end
                GROUP BY CAST(AppDate AS date)
                """).param("start",start).param("end",end).query(DailyCount.class).list();
    }

    public List<Count> appointmentStatuses() {
        return db.sql("""
                SELECT COALESCE(Status,N'Không rõ') label,COUNT(*) amount FROM dbo.Appointments GROUP BY Status
                """).query(Count.class).list();
    }

    public List<Amount> paidByMethod(boolean includeReceipts) {
        return db.sql("""
                SELECT COALESCE(i.PaymentMethod,N'Tiền mặt') label,SUM(%s) amount %s GROUP BY COALESCE(i.PaymentMethod,N'Tiền mặt')
                """.formatted(RECEIVED, PAID.formatted(revenue.transactions(includeReceipts)))).query(Amount.class).list();
    }

    public List<Count> topDepartments() {
        return db.sql("""
                SELECT TOP(5) d.DeptName label, COUNT(*) amount FROM dbo.Appointments a JOIN dbo.Employees e ON e.EmpID=a.DoctorID
                JOIN dbo.Departments d ON d.DeptID=e.DeptID GROUP BY d.DeptName ORDER BY COUNT(*) DESC,d.DeptName
                """).query(Count.class).list();
    }
}
