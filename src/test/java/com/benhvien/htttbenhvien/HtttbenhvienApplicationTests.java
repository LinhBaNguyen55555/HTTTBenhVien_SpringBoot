package com.benhvien.htttbenhvien;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Table;
import jakarta.persistence.metamodel.EntityType;
import java.util.HashSet;
import java.util.Map;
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
        // Payment tables are accessed through JDBC, not JPA entities.
        var paymentTables = Map.of(
                "PaymentTransactions", "TransactionID,InvoiceID,TxnRef,Amount,Status",
                "PaymentTransactionLines", "TransactionID,MedicineID,Quantity",
                "PrescriptionPayments", "PrescriptionID,InvoiceID,TotalAmount,PaymentDate",
                "PrescriptionPaymentDetails", "PrescriptionID,MedicineID,Quantity");
        paymentTables.forEach((table, columns) -> {
            assertThat(mappedTables.add(table)).as(table).isTrue();
            jdbc.queryForList("SELECT " + columns + " FROM dbo." + table + " WHERE 1=0");
        });
        assertThat(mappedTables).containsExactlyInAnyOrderElementsOf(tables);
    }

}
