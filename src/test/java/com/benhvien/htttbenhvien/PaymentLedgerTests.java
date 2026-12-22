package com.benhvien.htttbenhvien;

import com.benhvien.htttbenhvien.dto.request.DispenseRequest;
import com.benhvien.htttbenhvien.dto.request.PaymentRequest;
import com.benhvien.htttbenhvien.service.*;
import com.benhvien.htttbenhvien.security.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@SpringBootTest(properties={"VNPAY_TMN_CODE=TESTONLY","VNPAY_HASH_SECRET=ledger-test-secret","hospital.payment-ledger-enabled=true","hospital.separate-prescription-payments=true"})
@AutoConfigureMockMvc
@TestPropertySource(locations="classpath:hospital-test.properties",properties={"hospital.payment-ledger-enabled=true","hospital.separate-prescription-payments=true"})
@Transactional
class PaymentLedgerTests {
    @Autowired JdbcTemplate db;
    @Autowired VnPayService vnPay;
    @Autowired PharmacyService pharmacy;
    @Autowired PrescriptionPayments receipts;
    @Autowired PrescriptionDirectory directory;
    @Autowired RevenueSource revenue;
    @Autowired CashierBilling cashier;
    @Autowired MockMvc mvc;
    int patient,doctor,record,invoice,medicine,rx;
    String label="LEDGER "+UUID.randomUUID().toString().substring(0,8);
    private int id(String sql,Object... args){return db.queryForObject(sql,Integer.class,args);}
    @BeforeEach void setup() {
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        assertThat(id("SELECT COUNT(*) FROM sys.tables WHERE name IN ('PaymentTransactions','PaymentTransactionLines')")).isEqualTo(2);
        patient=id("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",label);
        int dept=id("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",label);
        doctor=id("INSERT dbo.Employees(FullName,DeptID,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",label,dept);
        record=id("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)",patient,doctor);
        invoice=id("INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,PatientAmount,Status,PaymentMethod,PaymentDate) OUTPUT inserted.InvoiceID VALUES(?,?,250000,250000,'Paid',N'Tiền mặt','20250101')",patient,record);
        medicine=id("INSERT dbo.Medicines(MedicineName,Price,StockQuantity,IsActive,ExpiryDate) OUTPUT inserted.MedicineID VALUES(?,12500,8,1,DATEADD(day,30,GETDATE()))",label);
        rx=id("INSERT dbo.Prescriptions(RecordID,DoctorID,Status) OUTPUT inserted.PrescriptionID VALUES(?,?,'ChoCapPhat')",record,doctor);
        db.update("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity,Dosage) VALUES(?,?,2,N'Sáng tối')",rx,medicine);
        receipts.open(rx,invoice);
    }
    private HospitalPrincipal principal(Workspace role){return new HospitalPrincipal(1,doctor,null,label,role);}
    private RequestPostProcessor as(Workspace role){return authentication(UsernamePasswordAuthenticationToken.authenticated(principal(role),null,AuthorityUtils.createAuthorityList("ROLE_"+role)));}
    private String open() {return reference(vnPay.prescriptionUrl(rx,new BigDecimal("25000"),doctor,"127.0.0.1"));}
    private static String reference(String url){return UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("vnp_TxnRef");}
    private Map<String,String[]> signed(String ref,String response,String amount) throws Exception {
        var fields=new TreeMap<String,String>();
        fields.put("vnp_TxnRef",ref);fields.put("vnp_TmnCode","TESTONLY");fields.put("vnp_ResponseCode",response);
        fields.put("vnp_TransactionStatus",response);fields.put("vnp_Amount",amount);
        fields.put("vnp_TransactionNo","TEST"+UUID.randomUUID().toString().replace("-",""));
        var encoded=new StringJoiner("&");fields.forEach((k,v)->encoded.add(k+"="+v));
        var mac=Mac.getInstance("HmacSHA512");mac.init(new SecretKeySpec("ledger-test-secret".getBytes(StandardCharsets.UTF_8),"HmacSHA512"));
        var result=new HashMap<String,String[]>();fields.forEach((k,v)->result.put(k,new String[]{v}));
        result.put("vnp_SecureHash",new String[]{HexFormat.of().formatHex(mac.doFinal(encoded.toString().getBytes(StandardCharsets.UTF_8)))});
        return result;
    }
    private void originalUnchanged(){assertThat(id("SELECT COUNT(*) FROM dbo.Invoices WHERE InvoiceID=? AND Status='Paid' AND PatientAmount=250000 AND PaymentDate='20250101'",invoice)).isOne();}
    private String state(String ref){return db.queryForObject("SELECT Status FROM dbo.PaymentTransactions WHERE TxnRef=?",String.class,ref);}

    @Test void onlineSupplementReducesDebtPreservesOriginalAndDispensesOnceAtPaidPrice() throws Exception {
        var debt=revenue.outstanding();
        String ref=open();
        var callback=signed(ref,"00","2500000");
        assertThat(vnPay.settle(callback)).containsEntry("RspCode","00");
        assertThat(vnPay.settle(callback)).containsEntry("RspCode","02");
        assertThat(state(ref)).isEqualTo("Paid");
        assertThat(revenue.outstanding()).isEqualByComparingTo(debt.subtract(new BigDecimal("25000")));
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(8);
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPayments WHERE PrescriptionID=? AND PaymentMethod='VNPay' AND TotalAmount=25000 AND PaymentDate IS NOT NULL",rx)).isOne();
        db.update("UPDATE dbo.Medicines SET Price=99000 WHERE MedicineID=?",medicine);
        pharmacy.dispense(new DispenseRequest(rx,false,null,null));
        assertThatThrownBy(()->pharmacy.dispense(new DispenseRequest(rx,false,null,null))).isInstanceOf(IllegalArgumentException.class);
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(6);
        assertThat(pharmacy.print(rx,null,false).total()).isEqualTo(new BigDecimal("25000.00"));
        originalUnchanged();
    }
    @Test void failedPaymentKeepsReceiptUnpaidAndStockUntouched() throws Exception {
        String ref=open();var debt=revenue.outstanding();
        assertThat(vnPay.settle(signed(ref,"24","2500000"))).containsEntry("RspCode","99");
        assertThat(state(ref)).isEqualTo("Failed");
        assertThat(revenue.outstanding()).isEqualByComparingTo(debt);
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPayments WHERE PrescriptionID=? AND PaymentDate IS NULL",rx)).isOne();
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(8);
    }
    @Test void changedPrescriptionGoesToReviewWithoutBookingRevenue() throws Exception {
        String ref=open();db.update("UPDATE dbo.PrescriptionDetails SET Quantity=3 WHERE PrescriptionID=?",rx);
        assertThat(vnPay.settle(signed(ref,"00","2500000"))).containsEntry("RspCode","04");
        assertThat(state(ref)).isEqualTo("Review");
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPaymentDetails WHERE PrescriptionID=?",rx)).isZero();
        originalUnchanged();
    }
    @Test void cashPaymentBeforeCallbackCannotBeCollectedAgain() throws Exception {
        String ref=open();pharmacy.dispense(new DispenseRequest(rx,true,doctor,new BigDecimal("25000")));
        assertThat(vnPay.settle(signed(ref,"00","2500000"))).containsEntry("RspCode","04");
        assertThat(state(ref)).isEqualTo("Review");
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(6);
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPaymentDetails WHERE PrescriptionID=?",rx)).isOne();
        originalUnchanged();
    }
    @Test void secondSuccessfulAttemptForSamePrescriptionRequiresReconciliation() throws Exception {
        String first=open(),second=open();
        assertThat(vnPay.settle(signed(first,"00","2500000"))).containsEntry("RspCode","00");
        assertThat(vnPay.settle(signed(second,"00","2500000"))).containsEntry("RspCode","04");
        assertThat(state(second)).isEqualTo("Review");
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPaymentDetails WHERE PrescriptionID=?",rx)).isOne();
    }
    @Test void cancelledPrescriptionKeepsTransactionHistory() throws Exception {
        String ref=open();directory.delete(principal(Workspace.DOCTOR),rx);
        assertThat(id("SELECT COUNT(*) FROM dbo.PaymentTransactions WHERE TxnRef=? AND PrescriptionID IS NULL AND TargetPrescriptionID=?",ref,rx)).isOne();
        assertThat(vnPay.settle(signed(ref,"00","2500000"))).containsEntry("RspCode","04");
        assertThat(state(ref)).isEqualTo("Review");originalUnchanged();
    }
    @Test void invalidSignatureUnknownReferenceAndAmountMismatchNeverSettleReceipt() throws Exception {
        String ref=open();var invalid=signed(ref,"00","2500000");invalid.put("vnp_SecureHash",new String[]{"0".repeat(128)});
        assertThat(vnPay.settle(invalid)).containsEntry("RspCode","97");
        assertThat(vnPay.settle(signed(ref,"00","1"))).containsEntry("RspCode","04");
        assertThat(vnPay.settle(signed("RX999999X"+"a".repeat(32),"00","2500000"))).containsEntry("RspCode","01");
        assertThat(state(ref)).isEqualTo("Pending");
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPaymentDetails WHERE PrescriptionID=?",rx)).isZero();
    }
    @Test void insufficientStockAtCallbackRequiresReview() throws Exception {
        String ref=open();db.update("UPDATE dbo.Medicines SET StockQuantity=1 WHERE MedicineID=?",medicine);
        assertThat(vnPay.settle(signed(ref,"00","2500000"))).containsEntry("RspCode","04");
        assertThat(state(ref)).isEqualTo("Review");
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(1);
    }
    @Test void reportKeepsPreviousMonthAndCountsOnlyUnpaidMedicineAsAdditionalDebt() throws Exception {
        var report = mvc.perform(get("/Admin/FinancialReport").with(as(Workspace.ADMIN))
                        .param("timeRange", "custom_month").param("year", "2025").param("month", "2"))
                .andExpect(status().isOk()).andReturn().getModelAndView().getModel();
        assertThat(report.get("previousPeriod")).isEqualTo("tháng trước");
        var january = mvc.perform(get("/Admin/FinancialReport").with(as(Workspace.ADMIN))
                        .param("timeRange", "custom_month").param("year", "2025").param("month", "1"))
                .andExpect(status().isOk()).andReturn().getModelAndView().getModel();
        assertThat((BigDecimal)report.get("previousRevenue")).isEqualByComparingTo((BigDecimal)january.get("totalRevenue"));
        assertThat((BigDecimal)report.get("totalUnpaid")).isEqualByComparingTo(revenue.outstanding());
        originalUnchanged();
    }
    @Test void adminCanOnlyViewTheTwoDesksWithLedgerEnabled() throws Exception {
        for (String desk : java.util.List.of("CashierWorkspace", "PharmacyWorkspace")) {
            String base = "/Admin/" + desk;
            var response = mvc.perform(get(base + "/Index").with(as(Workspace.ADMIN)))
                    .andExpect(status().isOk()).andReturn().getResponse();
            var main = org.jsoup.Jsoup.parse(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                    .selectFirst("main");
            assertThat(main.text()).contains("Chỉ xem");
            assertThat(main.select("form, a[href*=Workspace], [data-toggle=modal], [type=submit]")).isEmpty();
            mvc.perform(get(base + "/Transactions").with(as(Workspace.ADMIN))).andExpect(status().isForbidden());
        }
    }
    @Test void historyAndOnlineButtonRespectWorkspacePermissions() throws Exception {
        String ref=open();
        mvc.perform(get("/Admin/PharmacyWorkspace/Index").with(as(Workspace.PHARMACY)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("CreateVnpayPayment")))
                .andExpect(content().string(containsString("/Admin/PharmacyWorkspace/Transactions")));
        mvc.perform(get("/Admin/CashierWorkspace/Index").with(as(Workspace.CASHIER)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("/Admin/CashierWorkspace/Transactions")));
        mvc.perform(get("/Admin/PharmacyWorkspace/Transactions").with(as(Workspace.PHARMACY)).param("search",ref))
                .andExpect(status().isOk()).andExpect(content().string(containsString(ref)));
        mvc.perform(get("/Admin/CashierWorkspace/Transactions").with(as(Workspace.PHARMACY))).andExpect(status().isForbidden());
        mvc.perform(get("/Admin/CashierWorkspace/Transactions").with(as(Workspace.ACCOUNTING)).param("search",ref))
                .andExpect(status().isOk()).andExpect(content().string(containsString(ref)));
        mvc.perform(get("/Admin/PharmacyWorkspace/Transactions").with(as(Workspace.PATIENT))).andExpect(status().isForbidden());
    }
    @Test void ordinaryInvoiceUsesStoredAmountAndRejectsDuplicate() throws Exception {
        int r=id("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)",patient,doctor);
        int bill=id("INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,Status) OUTPUT inserted.InvoiceID VALUES(?,?,100000,'Pending')",patient,r);
        String url=cashier.collect(new PaymentRequest(bill,new BigDecimal("20000"),new BigDecimal("5000"),"VNPay","127.0.0.1"));
        String ref=reference(url);var callback=signed(ref,"00","7500000");
        assertThat(vnPay.settle(callback)).containsEntry("RspCode","00");
        assertThat(vnPay.settle(callback)).containsEntry("RspCode","02");
        assertThat(id("SELECT CONVERT(int,PatientAmount) FROM dbo.Invoices WHERE InvoiceID=? AND Status='DaThanhToan'",bill)).isEqualTo(75000);
        assertThat(state(ref)).isEqualTo("Paid");originalUnchanged();
    }
    @Test void reconciliationBlocksNewOnlineAndCashCollection() throws Exception {
        String ref=open();
        db.update("UPDATE dbo.PrescriptionDetails SET Quantity=3 WHERE PrescriptionID=?",rx);
        assertThat(vnPay.settle(signed(ref,"00","2500000"))).containsEntry("RspCode","04");
        assertThatThrownBy(()->vnPay.prescriptionUrl(rx,new BigDecimal("37500"),doctor,"127.0.0.1"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("đối soát");
        assertThatThrownBy(()->pharmacy.dispense(new DispenseRequest(rx,true,doctor,new BigDecimal("37500"))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("đối soát");
        assertThat(id("SELECT StockQuantity FROM dbo.Medicines WHERE MedicineID=?",medicine)).isEqualTo(8);
        assertThat(id("SELECT COUNT(*) FROM dbo.PrescriptionPayments WHERE PrescriptionID=? AND PaymentDate IS NULL",rx)).isOne();
    }
    @Test void invalidHistoryFilterReturnsBadRequest() throws Exception {
        mvc.perform(get("/Admin/CashierWorkspace/Transactions").with(as(Workspace.ACCOUNTING)).param("status","invalid"))
                .andExpect(status().isBadRequest());
    }}