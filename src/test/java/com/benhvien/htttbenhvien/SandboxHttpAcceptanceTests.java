package com.benhvien.htttbenhvien;

import com.benhvien.htttbenhvien.dto.request.DispenseRequest;
import com.benhvien.htttbenhvien.dto.request.PaymentRequest;
import com.benhvien.htttbenhvien.service.*;
import java.math.BigDecimal;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties={
 "spring.datasource.url=jdbc:sqlserver://localhost:1433;databaseName=HTTTBENHVIEN_SPRING_TEST;integratedSecurity=true;authenticationScheme=NativeAuthentication;encrypt=true;trustServerCertificate=true;loginTimeout=10",
 "spring.jpa.hibernate.ddl-auto=none","spring.sql.init.mode=never",
 "hospital.payment-ledger-enabled=true","hospital.separate-prescription-payments=true",
 "VNPAY_URL=https://sandbox.vnpayment.vn/paymentv2/vpcpay.html",
 "VNPAY_RETURN_URL=http://localhost:18081/Admin/CashierWorkspace/PaymentCallbackVnpay"
})
@EnabledIfEnvironmentVariable(named="CHECK_VNPAY_HTTP_ACCEPTANCE",matches="true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SandboxHttpAcceptanceTests {
    @Autowired JdbcTemplate db;
    @Autowired PlatformTransactionManager manager;
    @Autowired CashierBilling cashier;
    @Autowired VnPayService vnPay;
    @Autowired PrescriptionPayments receipts;
    @Autowired PharmacyService pharmacy;
    @Value("${VNPAY_TMN_CODE:}") String merchant;
    @Value("${VNPAY_HASH_SECRET:}") String secret;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NEVER).build();
    int patient,dept,doctor,record,bill,labRecord,labBill,medicine,rx,passed;
    String publicIpn;
    private int id(String sql,Object... args){return db.queryForObject(sql,Integer.class,args);}
    @BeforeEach void fixture(){
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        assertThat(merchant.isBlank() || secret.isBlank()).as("Sandbox credentials must be entered locally").isFalse();
        publicIpn=System.getenv("VNPAY_PUBLIC_IPN_URL");
        String domain=System.getenv("VNPAY_NGROK_DOMAIN");
        assertThat(domain).matches("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?[.]ngrok-free[.](dev|app)");
        assertThat(publicIpn).isEqualTo("https://"+domain+"/vnpay/ipn");
        new TransactionTemplate(manager).executeWithoutResult(unused->{
            String label="SANDBOX ONLY "+UUID.randomUUID().toString().substring(0,8);
            patient=id("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",label);
            dept=id("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",label);
            doctor=id("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",label,dept);
            record=id("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)",patient,doctor);
            bill=id("INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,PatientAmount,Status) OUTPUT inserted.InvoiceID VALUES(?,?,10000,10000,'ChuaThanhToan')",patient,record);
            db.update("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemName,Quantity,UnitPrice) VALUES(?,N'Dịch vụ',N'KIỂM THỬ SANDBOX',1,10000)",bill);
            labRecord=id("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)",patient,doctor);
            labBill=id("INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,PatientAmount,Status,PaymentDate,PaymentMethod) OUTPUT inserted.InvoiceID VALUES(?,?,250000,250000,'Paid','20250101',N'Tiền mặt')",patient,labRecord);
            medicine=id("INSERT dbo.Medicines(MedicineName,Price,StockQuantity,IsActive,ExpiryDate) OUTPUT inserted.MedicineID VALUES(?,5000,8,1,DATEADD(day,30,GETDATE()))",label);
            rx=id("INSERT dbo.Prescriptions(RecordID,DoctorID,Status) OUTPUT inserted.PrescriptionID VALUES(?,?,'ChoCapPhat')",labRecord,doctor);
            db.update("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity,Dosage) VALUES(?,?,2,N'KIỂM THỬ')",rx,medicine);
            receipts.open(rx,labBill);
        });
    }
    @AfterEach void cleanup(){
        if(patient==0)return;
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        new TransactionTemplate(manager).executeWithoutResult(unused->{
            db.update("DELETE l FROM dbo.PaymentTransactionLines l JOIN dbo.PaymentTransactions t ON t.TransactionID=l.TransactionID WHERE t.InvoiceID IN (?,?)",bill,labBill);
            db.update("DELETE dbo.PaymentTransactions WHERE InvoiceID IN (?,?)",bill,labBill);
            db.update("DELETE dbo.PrescriptionPaymentDetails WHERE PrescriptionID=?",rx);
            db.update("DELETE dbo.PrescriptionPayments WHERE PrescriptionID=?",rx);
            db.update("DELETE dbo.PrescriptionDetails WHERE PrescriptionID=?",rx);
            db.update("DELETE dbo.Prescriptions WHERE PrescriptionID=?",rx);
            db.update("DELETE dbo.InvoiceDetails WHERE InvoiceID IN (?,?)",bill,labBill);
            db.update("DELETE dbo.Invoices WHERE InvoiceID IN (?,?)",bill,labBill);
            db.update("DELETE dbo.MedicalRecords WHERE RecordID IN (?,?)",record,labRecord);
            db.update("DELETE dbo.Medicines WHERE MedicineID=?",medicine);
            db.update("DELETE dbo.Employees WHERE EmpID=?",doctor);
            db.update("DELETE dbo.Departments WHERE DeptID=?",dept);
            db.update("DELETE dbo.Patients WHERE PatientID=?",patient);
        });
        patient=0;
    }
    private String reference(String url){
        var uri=URI.create(url);assertThat(uri.getScheme()).isEqualTo("https");assertThat(uri.getHost()).isEqualTo("sandbox.vnpayment.vn");
        return UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("vnp_TxnRef");
    }
    private String invoiceUrl(){return cashier.collect(new PaymentRequest(bill,BigDecimal.ZERO,BigDecimal.ZERO,"VNPay","127.0.0.1"));}
    private String drugUrl(){return vnPay.prescriptionUrl(rx,new BigDecimal("10000"),doctor,"127.0.0.1");}
    private String signed(String ref,String response,String amount,boolean valid) throws Exception {
        var fields=new TreeMap<String,String>();fields.put("vnp_TxnRef",ref);fields.put("vnp_TmnCode",merchant);
        fields.put("vnp_ResponseCode",response);fields.put("vnp_TransactionStatus",response);fields.put("vnp_Amount",amount);
        fields.put("vnp_TransactionNo","SYNTH"+UUID.randomUUID().toString().replace("-",""));
        var query=new StringJoiner("&");fields.forEach((k,v)->query.add(URLEncoder.encode(k,StandardCharsets.UTF_8)+"="+URLEncoder.encode(v,StandardCharsets.UTF_8)));
        var mac=Mac.getInstance("HmacSHA512");mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA512"));
        return query+"&vnp_SecureHash="+(valid?HexFormat.of().formatHex(mac.doFinal(query.toString().getBytes(StandardCharsets.UTF_8))):"0".repeat(128));
    }
    private HttpResponse<String> get(String base,String query) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(base+"?"+query)).GET().timeout(Duration.ofSeconds(25)).build(),HttpResponse.BodyHandlers.ofString());
    }
    private String ipn(String query) throws Exception {
        var response=get(publicIpn,query);assertThat(response.statusCode()).isEqualTo(200);
        var result=Pattern.compile("RspCode[^0-9]*([0-9]{2})").matcher(response.body());
        assertThat(result.find()).as("Public IPN must return a VNPay JSON response").isTrue();return result.group(1);
    }
    private void callback(String query) throws Exception {
        var response=get("http://127.0.0.1:18081/Admin/CashierWorkspace/PaymentCallbackVnpay",query);
        assertThat(response.statusCode()).isEqualTo(200);
    }
    private void originalLabUnchanged(){assertThat(id("SELECT COUNT(*) FROM dbo.Invoices WHERE InvoiceID=? AND Status='Paid' AND TotalAmount=250000 AND PatientAmount=250000 AND PaymentDate='20250101'",labBill)).isOne();}
    @Test void syntheticInvoiceIpnOverPublicTunnelThenCallbackPersistsOnce() throws Exception {
        String ref=reference(invoiceUrl()),query=signed(ref,"00","1000000",true);
        assertThat(ipn(query)).isEqualTo("00");callback(query);assertThat(ipn(query)).isEqualTo("02");
        assertThat(id("SELECT COUNT(*) FROM dbo.Invoices WHERE InvoiceID=? AND Status='DaThanhToan' AND PatientAmount=10000 AND PaymentMethod='VNPay'",bill)).isOne();
        assertThat(id("SELECT COUNT(*) FROM dbo.PaymentTransactions WHERE TxnRef=? AND Status='Paid'",ref)).isOne();
        System.out.println("SANDBOX_TRANSPORT_VERIFIED invoice="+bill+" sqlStatus=DaThanhToan duplicate=02");passed++;
    }
    @Test void syntheticDrugCallbackThenPublicIpnPreservesOriginalAndDispensesOnce() throws Exception {
        String ref=reference(drugUrl()),query=signed(ref,"00","1000000",true);
        callback(query);assertThat(ipn(query)).isEqualTo("02");
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPayments WHERE PrescriptionID=? AND PaymentDate IS NOT NULL AND PaymentMethod='VNPay' AND TotalAmount=10000",rx)).isOne();
        pharmacy.dispense(new DispenseRequest(rx,false,null,null));
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(6);
        originalLabUnchanged();System.out.println("SANDBOX_TRANSPORT_VERIFIED prescription="+rx+" receipt=Paid originalLab=unchanged");passed++;
    }
    @Test void syntheticWrongSignatureAndAmountDoNotPayInvoice() throws Exception {
        String ref=reference(invoiceUrl());
        assertThat(ipn(signed(ref,"00","1000000",false))).isEqualTo("97");
        assertThat(ipn(signed(ref,"00","1",true))).isEqualTo("04");
        assertThat(id("SELECT COUNT(*) FROM dbo.Invoices WHERE InvoiceID=? AND Status='ChuaThanhToan'",bill)).isOne();passed++;
    }
    @Test void syntheticFailedNotificationKeepsInvoiceUnpaid() throws Exception {
        String ref=reference(invoiceUrl()),query=signed(ref,"24","1000000",true);
        assertThat(ipn(query)).isEqualTo("99");callback(query);
        assertThat(id("SELECT COUNT(*) FROM dbo.Invoices WHERE InvoiceID=? AND Status='ChuaThanhToan'",bill)).isOne();
        assertThat(id("SELECT COUNT(*) FROM dbo.PaymentTransactions WHERE TxnRef=? AND Status='Failed'",ref)).isOne();passed++;
    }
    private static String json(String value){
        var out=new StringBuilder().append((char)34);
        for(char c:value.toCharArray()){
            if(c==34 || c==92)out.append((char)92);
            out.append(c);
        }
        return out.append((char)34).toString();
    }
    @AfterAll void prepareOptionalRealGatewayCheckouts() throws Exception {
        if(passed!=4 || !"true".equals(System.getenv("PREPARE_VNPAY_BANK_CHECKOUTS")))return;
        String run=System.getenv("VNPAY_ACCEPTANCE_RUN_ID");
        if(run==null || !run.matches("[a-f0-9-]{36}"))throw new IllegalStateException("Invalid acceptance run ID");
        fixture();
        String invoiceLink=invoiceUrl(),drugLink=drugUrl();
        String data="{"+json("runId")+":"+json(run)+","+json("invoiceId")+":"+bill+","+json("labInvoiceId")+":"+labBill+","+json("prescriptionId")+":"+rx+
          ","+json("invoiceRef")+":"+json(reference(invoiceLink))+","+json("prescriptionRef")+":"+json(reference(drugLink))+
          ","+json("invoiceUrl")+":"+json(invoiceLink)+","+json("prescriptionUrl")+":"+json(drugLink)+","+json("amountEach")+":10000}";
        Path out=Path.of(".local","vnpay-sandbox","acceptance-"+run+"-checkouts.json");
        Files.createDirectories(out.getParent());Files.writeString(out,data,StandardCharsets.UTF_8);
        // These synthetic patient/medicine rows remain ONLY in the test DB for optional bank-side verification.
    }
}