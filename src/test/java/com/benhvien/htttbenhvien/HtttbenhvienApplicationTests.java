package com.benhvien.htttbenhvien;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Table;
import jakarta.persistence.metamodel.EntityType;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@TestPropertySource("classpath:hospital-test.properties")
class HtttbenhvienApplicationTests {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Transactional(readOnly = true)
    void mapsEveryHospitalTableAndCanSelectItsColumns() {
        var tables = jdbc.queryForList("""
                SELECT name FROM sys.tables
                WHERE schema_id = SCHEMA_ID('dbo')
                  AND is_ms_shipped = 0 AND name <> 'sysdiagrams'
                """, String.class);
        Set<String> mappedTables = new HashSet<>();
        for (EntityType<?> entity : entityManager.getMetamodel().getEntities()) {
            var table = entity.getJavaType().getAnnotation(Table.class);
            assertThat(mappedTables.add(table.name())).as(table.name()).isTrue();
            entityManager.createQuery("select e from " + entity.getName() + " e where 1 = 0",
                    entity.getJavaType()).getResultList();
        }
        // The optional prescription-payment tables are accessed through JDBC.
        // If installed, both tables and all columns used for settlement must be readable.
        if (tables.contains("PrescriptionPayments") || tables.contains("PrescriptionPaymentDetails")) {
            jdbc.queryForList("""
                    SELECT TOP (0) PrescriptionID, InvoiceID, CreatedAt, PaymentDate, PaymentMethod, CollectedBy, TotalAmount
                    FROM dbo.PrescriptionPayments
                    """);
            jdbc.queryForList("""
                    SELECT TOP (0) PrescriptionID, MedicineID, MedicineName, Quantity, UnitPrice
                    FROM dbo.PrescriptionPaymentDetails
                    """);
            mappedTables.add("PrescriptionPayments");
            mappedTables.add("PrescriptionPaymentDetails");
        }
        if (tables.contains("PaymentTransactions") || tables.contains("PaymentTransactionLines")) {
            jdbc.queryForList("""
                    SELECT TOP (0) TransactionID, TxnRef, Kind, InvoiceID, PrescriptionID, TargetPrescriptionID,
                           CollectedBy, Amount, BhytAmount, DiscountAmount, Status, CreatedAt, ExpiresAt,
                           CompletedAt, ResponseCode, ProviderTransactionNo, Message
                    FROM dbo.PaymentTransactions
                    """);
            jdbc.queryForList("""
                    SELECT TOP (0) TransactionID, MedicineID, MedicineName, Quantity, UnitPrice, Dosage
                    FROM dbo.PaymentTransactionLines
                    """);
            mappedTables.add("PaymentTransactions");
            mappedTables.add("PaymentTransactionLines");
        }
        assertThat(mappedTables).containsExactlyInAnyOrderElementsOf(tables);
    }

}
