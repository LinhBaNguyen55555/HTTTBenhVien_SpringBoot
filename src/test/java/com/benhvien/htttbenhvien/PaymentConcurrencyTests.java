package com.benhvien.htttbenhvien;

import com.benhvien.htttbenhvien.dto.request.DispenseRequest;
import com.benhvien.htttbenhvien.service.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties={"VNPAY_TMN_CODE=TESTONLY","VNPAY_HASH_SECRET=ledger-test-secret","hospital.payment-ledger-enabled=true","hospital.separate-prescription-payments=true"})
@AutoConfigureMockMvc
@TestPropertySource(locations="classpath:hospital-test.properties",properties={"hospital.payment-ledger-enabled=true","hospital.separate-prescription-payments=true"})
class PaymentConcurrencyTests {
    @Autowired JdbcTemplate db;
    @Autowired PlatformTransactionManager manager;
    @Autowired VnPayService vnPay;
    @Autowired PharmacyService pharmacy;
    @Autowired PrescriptionPayments receipts;
    int patient,dept,doctor,record,invoice,medicine,rx;
    TransactionTemplate transaction;
    private int id(String sql,Object... args){return db.queryForObject(sql,Integer.class,args);}
    @BeforeEach void setup(){
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        transaction=new TransactionTemplate(manager);
        transaction.executeWithoutResult(unused->{
            String label="CONCURRENT "+UUID.randomUUID().toString().substring(0,8);
            patient=id("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",label);
            dept=id("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",label);
            doctor=id("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",label,dept);
            record=id("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)",patient,doctor);
            invoice=id("INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,PatientAmount,Status,PaymentDate) OUTPUT inserted.InvoiceID VALUES(?,?,250000,250000,'Paid','20250101')",patient,record);
            medicine=id("INSERT dbo.Medicines(MedicineName,Price,StockQuantity,IsActive,ExpiryDate) OUTPUT inserted.MedicineID VALUES(?,12500,2,1,DATEADD(day,30,GETDATE()))",label);
            rx=prescribe();
        });
    }
    private int prescribe(){
        int key=id("INSERT dbo.Prescriptions(RecordID,DoctorID,Status) OUTPUT inserted.PrescriptionID VALUES(?,?,'ChoCapPhat')",record,doctor);
        db.update("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity,Dosage) VALUES(?,?,2,N'Sáng tối')",key,medicine);
        receipts.open(key,invoice);return key;
    }
    @AfterEach void cleanup(){
        // Delete only rows created by this fixture, after both worker transactions have ended.
        if(transaction==null) return;
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        transaction.executeWithoutResult(unused->{
            db.update("DELETE l FROM dbo.PaymentTransactionLines l JOIN dbo.PaymentTransactions t ON t.TransactionID=l.TransactionID WHERE t.InvoiceID=?",invoice);
            db.update("DELETE dbo.PaymentTransactions WHERE InvoiceID=?",invoice);
            db.update("DELETE d FROM dbo.PrescriptionPaymentDetails d JOIN dbo.Prescriptions p ON p.PrescriptionID=d.PrescriptionID WHERE p.RecordID=?",record);
            db.update("DELETE dbo.PrescriptionPayments WHERE InvoiceID=?",invoice);
            db.update("DELETE d FROM dbo.PrescriptionDetails d JOIN dbo.Prescriptions p ON p.PrescriptionID=d.PrescriptionID WHERE p.RecordID=?",record);
            db.update("DELETE dbo.Prescriptions WHERE RecordID=?",record);
            db.update("DELETE dbo.InvoiceDetails WHERE InvoiceID=?",invoice);
            db.update("DELETE dbo.Invoices WHERE InvoiceID=?",invoice);
            db.update("DELETE dbo.MedicalRecords WHERE RecordID=?",record);
            db.update("DELETE dbo.Medicines WHERE MedicineID=?",medicine);
            db.update("DELETE dbo.Employees WHERE EmpID=?",doctor);
            db.update("DELETE dbo.Departments WHERE DeptID=?",dept);
            db.update("DELETE dbo.Patients WHERE PatientID=?",patient);
        });
    }
    private List<String> race(Supplier<String> first,Supplier<String> second) throws Exception {
        var ready=new CountDownLatch(2);var start=new CountDownLatch(1);
        var pool=Executors.newFixedThreadPool(2);
        try {
            var a=pool.submit(()->{ready.countDown();if(!start.await(10,TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");return first.get();});
            var b=pool.submit(()->{ready.countDown();if(!start.await(10,TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");return second.get();});
            assertThat(ready.await(10,TimeUnit.SECONDS)).isTrue();start.countDown();
            return List.of(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS));
        } finally {pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
    }
    private String collect(int key){
        try{pharmacy.dispense(new DispenseRequest(key,true,doctor,new BigDecimal("25000")));return "issued";}
        catch(IllegalArgumentException ex){return "rejected";}
    }
    private Map<String,String[]> callback(String ref) throws Exception {
        var fields=new TreeMap<String,String>();fields.put("vnp_TxnRef",ref);fields.put("vnp_TmnCode","TESTONLY");
        fields.put("vnp_ResponseCode","00");fields.put("vnp_TransactionStatus","00");fields.put("vnp_Amount","2500000");
        fields.put("vnp_TransactionNo","RACE"+UUID.randomUUID().toString().replace("-",""));
        var encoded=new StringJoiner("&");fields.forEach((k,v)->encoded.add(k+"="+v));
        var mac=Mac.getInstance("HmacSHA512");mac.init(new SecretKeySpec("ledger-test-secret".getBytes(StandardCharsets.UTF_8),"HmacSHA512"));
        var result=new HashMap<String,String[]>();fields.forEach((k,v)->result.put(k,new String[]{v}));
        result.put("vnp_SecureHash",new String[]{HexFormat.of().formatHex(mac.doFinal(encoded.toString().getBytes(StandardCharsets.UTF_8)))});return result;
    }
    @Test void concurrentCashCollectionIssuesPrescriptionOnce() throws Exception {
        assertThat(race(()->collect(rx),()->collect(rx))).containsExactlyInAnyOrder("issued","rejected");
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isZero();
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPayments WHERE PrescriptionID=? AND PaymentDate IS NOT NULL",rx)).isOne();
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPaymentDetails WHERE PrescriptionID=?",rx)).isOne();
    }
    @Test void competingPrescriptionsCannotDriveLastStockNegative() throws Exception {
        int other=transaction.execute(unused->prescribe());
        assertThat(race(()->collect(rx),()->collect(other))).containsExactlyInAnyOrder("issued","rejected");
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isZero();
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPayments WHERE InvoiceID=? AND PaymentDate IS NOT NULL",invoice)).isOne();
    }
    @Test void concurrentSignedCallbacksBookReceiptOnce() throws Exception {
        String url=vnPay.prescriptionUrl(rx,new BigDecimal("25000"),doctor,"127.0.0.1");
        String ref=UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("vnp_TxnRef");
        var input=callback(ref);
        assertThat(race(()->vnPay.settle(input).get("RspCode"),()->vnPay.settle(input).get("RspCode"))).containsExactlyInAnyOrder("00","02");
        assertThat(id("SELECT COUNT(*) FROM dbo.PaymentTransactions WHERE TxnRef=? AND Status='Paid'",ref)).isOne();
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPaymentDetails WHERE PrescriptionID=?",rx)).isOne();
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(2);
    }
    @Test void rollbackRestoresStockReceiptDetailsAndPrescriptionStatus(){
        assertThatThrownBy(()->transaction.executeWithoutResult(unused->{
            pharmacy.dispense(new DispenseRequest(rx,true,doctor,new BigDecimal("25000")));
            assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isZero();
            throw new IllegalStateException("Force rollback after dispensing");
        })).isInstanceOf(IllegalStateException.class).hasMessage("Force rollback after dispensing");
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(2);
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPayments WHERE PrescriptionID=? AND PaymentDate IS NULL",rx)).isOne();
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPaymentDetails WHERE PrescriptionID=?",rx)).isZero();
        assertThat(db.queryForObject("SELECT Status FROM dbo.Prescriptions WHERE PrescriptionID=?",String.class,rx)).isEqualTo("ChoCapPhat");
        assertThat(id("SELECT COUNT(*) FROM dbo.Invoices WHERE InvoiceID=? AND Status='Paid' AND PatientAmount=250000",invoice)).isOne();
    }
}