package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.FinancialReport;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import static com.benhvien.htttbenhvien.repository.RevenueRepository.PAID;
import static com.benhvien.htttbenhvien.repository.RevenueRepository.RECEIVED;

@Repository
@RequiredArgsConstructor
public class FinancialReportRepository {
    private final JdbcClient db;

    private final RevenueRepository revenue;

    public record Period(LocalDate start, LocalDate end, boolean all, boolean yearly, boolean includeReceipts) {
        Map<String,LocalDate> params() {
            return all ? Map.of() : Map.of("start", start, "end", end);
        }
    }

    private String filter(Period period) {
        return PAID.formatted(revenue.transactions(period.includeReceipts()))
                + (period.all() ? "" : " AND i.PaymentDate>=:start AND i.PaymentDate<:end");
    }

    public FinancialReport.Totals totals(Period period) {
        return db.sql("SELECT COALESCE(SUM("+RECEIVED+"),0) totalRevenue, COUNT(*) totalTransactions, "+
                "COALESCE(SUM(COALESCE(i.BhytAmount,0)+COALESCE(i.DiscountAmount,0)),0) totalDiscount "+filter(period))
                .params(period.params()).query(FinancialReport.Totals.class).single();
    }

    public BigDecimal previousRevenue(Period period, LocalDate previousStart) {
        return db.sql("SELECT COALESCE(SUM("+RECEIVED+"),0) " + filter(period))
                    .params(Map.of("start",previousStart,"end",period.start())).query(BigDecimal.class).single();
    }

    public List<FinancialReport.Bucket> buckets(Period period) {
        String part = period.all() ? "YEAR" : period.yearly() ? "MONTH" : "DAY";
        return db.sql("SELECT "+part+"(i.PaymentDate) bucket,SUM("+RECEIVED+") amount "+filter(period)+" GROUP BY "+part+"(i.PaymentDate)")
                .params(period.params()).query(FinancialReport.Bucket.class).list();
    }

    public List<FinancialReport.Method> methods(Period period) {
        return db.sql("SELECT COALESCE(i.PaymentMethod,N'Tiền mặt') method,SUM("+RECEIVED+") amount "+filter(period)+
                " GROUP BY COALESCE(i.PaymentMethod,N'Tiền mặt') ORDER BY method").params(period.params()).query(FinancialReport.Method.class).list();
    }

    public List<Map<String,Object>> topTransactions(Period period) {
        return db.sql("""
                SELECT TOP(5) i.InvoiceID, FORMAT(i.PaymentDate,'dd/MM/yyyy HH:mm') paymentDate,
                    (SELECT p.FullName FROM dbo.Patients p WHERE p.PatientID=i.PatientID) fullName,
                    i.PaymentMethod, %s AS patientAmount
                """.formatted(RECEIVED)+filter(period)+" ORDER BY "+RECEIVED+" DESC,i.InvoiceID DESC").params(period.params()).query().listOfRows();
    }
}
