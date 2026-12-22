package com.benhvien.htttbenhvien;

import com.benhvien.htttbenhvien.dto.response.InvoicePrint;
import java.math.BigDecimal;

import com.benhvien.htttbenhvien.security.*;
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
import org.springframework.test.web.servlet.request.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"VNPAY_TMN_CODE=TESTONLY","VNPAY_HASH_SECRET=integration-test-only"})
@AutoConfigureMockMvc
@TestPropertySource("classpath:hospital-test.properties")
@Transactional
class CashierWorkspaceTests {
    static final String BASE="/Admin/CashierWorkspace/";
    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    int patient;
    RequestPostProcessor cashier;
    String name="BN O'Brien "+UUID.randomUUID().toString().substring(0,8);

    @BeforeEach void setup() {
        assertThat(db.queryForObject("SELECT DB_NAME()",String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        patient=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",Integer.class,name);
        cashier=staff(Workspace.CASHIER);
    }

    private RequestPostProcessor staff(Workspace role) {
        var principal=new HospitalPrincipal(1,1,null,"Kiểm thử",role);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(principal,null,AuthorityUtils.createAuthorityList("ROLE_"+role)));
    }

    private int invoice(String status) {
        int dept=db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",Integer.class,name);
        int doctor=db.queryForObject("INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Bác sĩ')",Integer.class,dept,name);
        int record=db.queryForObject("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID VALUES(?,?)",Integer.class,patient,doctor);
        return db.queryForObject("INSERT dbo.Invoices(PatientID,RecordID,Status,TotalAmount) OUTPUT inserted.InvoiceID VALUES(?,?,?,250000)",Integer.class,patient,record,status);
    }

    private MockHttpServletRequestBuilder payment(int id,String method) {
        return post(BASE+"ProcessPayment").with(csrf()).with(cashier).param("invoiceId",""+id)
                .param("paymentMethod",method).param("bhytAmount","50000").param("discountAmount","10000");
    }

    @Test void showsOriginalDeskAndCollectsWithoutChargingTwice() throws Exception {
        int id=invoice("Pending");
        db.update("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Dịch vụ',0,N'Dịch vụ thử quầy thu',1,250000)",id);
        mvc.perform(get(BASE+"Index").with(staff(Workspace.ACCOUNTING))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Dịch vụ thử quầy thu"))).andExpect(content().string(containsString("Nợ Cấp cứu")));
        mvc.perform(get(BASE+"Index").with(staff(Workspace.DOCTOR))).andExpect(status().isForbidden());
        mvc.perform(payment(id,"Chuyển khoản")).andExpect(flash().attributeExists("success"));
        mvc.perform(payment(id,"Tiền mặt")).andExpect(flash().attributeExists("error"));
        var bill=db.queryForMap("SELECT PaymentMethod,PatientAmount,Status FROM dbo.Invoices WHERE InvoiceID=?",id);
        assertThat(bill.get("PaymentMethod")).isEqualTo("Chuyển khoản");
        assertThat(bill.get("Status")).isEqualTo("DaThanhToan");
        assertThat(((Number)bill.get("PatientAmount")).intValue()).isEqualTo(190000);
        mvc.perform(get(BASE+"PrintInvoice").with(cashier).param("id",""+id)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Biên lai thu tiền")));
        mvc.perform(get(BASE+"Index").with(cashier)).andExpect(status().isOk()).andExpect(content().string(containsString("190.000")));
    }

    @Test void protectsDraftsAndCollectsEmergencyDebt() throws Exception {
        int id=invoice("ChuaChot");
        mvc.perform(payment(id,"Tiền mặt")).andExpect(flash().attributeExists("error"));
        db.update("UPDATE dbo.Invoices SET Status='CapCuu_ChuaThanhToan' WHERE InvoiceID=?",id);
        mvc.perform(get(BASE+"Index").with(cashier)).andExpect(content().string(containsString("data-id=\""+id+"\"")));
        mvc.perform(post(BASE+"ProcessPayment").with(csrf()).with(cashier).param("invoiceId",""+id).param("bhytAmount","-2000"))
                .andExpect(flash().attributeExists("error"));
        mvc.perform(payment(id,"Thẻ tín dụng")).andExpect(flash().attributeExists("success"));
    }

    @Test void vnpayCashierDiscountsApplyOnlyToMatchingConfirmedPayment() throws Exception {
        int id=invoice("CapCuu_ChuaThanhToan");
        db.update("UPDATE dbo.Invoices SET Notes=? WHERE InvoiceID=?","Ghi chú cấp cứu",id);
        String location=mvc.perform(payment(id,"VNPay")).andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        var terms=UriComponentsBuilder.fromUriString(location).build().getQueryParams();
        assertThat(terms.getFirst("vnp_Amount")).isEqualTo("19000000");
        assertThat(terms.keySet()).allMatch(key->key.startsWith("vnp_"));
        String reference=terms.getFirst("vnp_TxnRef");
        mvc.perform(callback(reference,"00","19000000").param("vnp_Amount","19000000")).andExpect(jsonPath("$.RspCode").value("97"));
        mvc.perform(callback(reference,"00","19000000").param("vnp_Extra","invalid")).andExpect(jsonPath("$.RspCode").value("97"));
        mvc.perform(callback(reference,"00","24900000")).andExpect(jsonPath("$.RspCode").value("04"));
        mvc.perform(callback(reference,"24","19000000")).andExpect(jsonPath("$.RspCode").value("99"));
        assertThat(db.queryForObject("SELECT Status FROM dbo.Invoices WHERE InvoiceID=?",String.class,id)).isEqualTo("CapCuu_ChuaThanhToan");
        mvc.perform(callback(reference,"00","19000000")).andExpect(jsonPath("$.RspCode").value("00"));
        mvc.perform(callback(reference,"00","19000000")).andExpect(jsonPath("$.RspCode").value("02"));
        mvc.perform(paymentReturn("PaymentCallbackVnpay",reference,"00","19000000"))
                .andExpect(status().isOk())
                .andExpect(view().name("Areas/Admin/CashierWorkspace/PaymentCallbackVnpay"))
                .andExpect(content().string(containsString("Hóa đơn đã thanh toán")));
        mvc.perform(paymentReturn("PaymentCallbackVnpay",reference,"00","19000000").with(cashier))
                .andExpect(redirectedUrl(BASE+"Index"))
                .andExpect(flash().attribute("success","Hóa đơn đã thanh toán"));
        var bill=db.queryForMap("SELECT Notes,BhytAmount,DiscountAmount,PatientAmount FROM dbo.Invoices WHERE InvoiceID=?",id);
        assertThat(bill.get("Notes").toString()).isEqualTo("Ghi chú cấp cứu | VNPay TxnRef: "+reference+" | TransactionNo: ");
        assertThat(((Number)bill.get("BhytAmount")).intValue()).isEqualTo(50000);
        assertThat(((Number)bill.get("DiscountAmount")).intValue()).isEqualTo(10000);
        assertThat(((Number)bill.get("PatientAmount")).intValue()).isEqualTo(190000);
    }

    @Test void receptionCanReadButCannotChangeInvoices() throws Exception {
        int id=invoice("Pending");
        var desk=staff(Workspace.RECEPTION);
        String root="/Admin/Invoice/";
        mvc.perform(get("/Home/Index").with(desk)).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/Admin/Home/Index\"")))
                .andExpect(content().string(not(containsString("href=\"/workspace\""))));
        mvc.perform(get("/Admin/Account/Login").with(desk)).andExpect(redirectedUrl("/Admin/Home/Index"));
        mvc.perform(get("/workspace").with(desk)).andExpect(redirectedUrl("/Admin/ReceptionWorkspace/Index"));
        for(String path:List.of("Index","Details/"+id)) {
            var response=mvc.perform(get(root+path).with(desk).param("searchString",name))
                    .andExpect(status().isOk()).andReturn().getResponse();
            var doc=org.jsoup.Jsoup.parse(response.getContentAsString(StandardCharsets.UTF_8));
            assertThat(doc.select("a[href*='/Invoice/Create'],a[href*='/Invoice/Edit'],a[href*='/Invoice/Delete']")).isEmpty();
            if(path.equals("Index")) assertThat(doc.select("a[href$='/Invoice/Details/"+id+"']")).hasSize(1);
        }
        for(String path:List.of("Create","Edit/"+id,"Delete/"+id)) {
            mvc.perform(get(root+path).with(desk)).andExpect(status().isForbidden());
            mvc.perform(post(root+path).with(desk).with(csrf())).andExpect(status().isForbidden());
        }
        mvc.perform(post(BASE+"ProcessPayment").with(desk).with(csrf()).param("invoiceId",""+id))
                .andExpect(status().isForbidden());
        assertThat(db.queryForObject("SELECT Status FROM dbo.Invoices WHERE InvoiceID=?",String.class,id)).isEqualTo("Pending");
    }

    @Test void legacyPaymentLabelsAgreeAcrossInvoiceScreens() throws Exception {
        int paid = invoice("Paid");
        invoice("Pending");
        mvc.perform(get("/Admin/Invoice/Index").with(cashier).param("searchString",name).param("statusFilter","DaThanhToan"))
                .andExpect(model().attribute("paid",1)).andExpect(model().attribute("invoices",hasSize(1)));
        mvc.perform(get("/Admin/Invoice/Index").with(cashier).param("searchString",name).param("statusFilter","ChuaThanhToan"))
                .andExpect(model().attribute("unpaid",1L)).andExpect(model().attribute("invoices",hasSize(1)));
        mvc.perform(get("/Admin/Invoice/Details/"+paid).with(cashier))
                .andExpect(content().string(containsString("Đã thanh toán")));
        mvc.perform(get("/Admin/Invoice/Edit/"+paid).with(cashier))
                .andExpect(content().string(containsString("value=\"DaThanhToan\" selected=\"selected\"")));
    }

    @Test void managesInvoiceAndPreservesClinicalLineReferences() throws Exception {
        int setup=invoice("ChuaChot");
        int record=db.queryForObject("SELECT RecordID FROM dbo.Invoices WHERE InvoiceID=?",Integer.class,setup);
        db.update("DELETE dbo.Invoices WHERE InvoiceID=?",setup);
        String base="/Admin/Invoice/";
        mvc.perform(get(base+"Create").with(cashier)).andExpect(status().isOk());
        mvc.perform(post(base+"Create").with(cashier).with(csrf()).param("PatientId",""+patient))
                .andExpect(flash().attributeExists("error"));
        mvc.perform(post(base+"Create").with(cashier).with(csrf()).param("PatientId",""+patient).param("RecordId",""+record)
                .param("ItemNames","Dịch vụ, thứ nhất","Khoản khác").param("ItemTypes","Dịch vụ","Khác")
                .param("ItemQuantities","2","1").param("ItemPrices","50000","40000").param("BhytAmount","10000"))
                .andExpect(flash().attributeExists("success"));
        int id=db.queryForObject("SELECT InvoiceID FROM dbo.Invoices WHERE RecordID=?",Integer.class,record);
        assertThat(db.queryForObject("SELECT PatientAmount FROM dbo.Invoices WHERE InvoiceID=?",Integer.class,id)).isEqualTo(130000);
        int line=db.queryForObject("SELECT MIN(InvDetailID) FROM dbo.InvoiceDetails WHERE InvoiceID=?",Integer.class,id);
        db.update("UPDATE dbo.InvoiceDetails SET ItemID=88 WHERE InvDetailID=?",line);
        mvc.perform(get(base+"Index").with(cashier).param("searchString",""+id).param("statusFilter","ChuaThanhToan"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("#"+id)));
        mvc.perform(get(base+"Details/"+id).with(cashier)).andExpect(status().isOk()).andExpect(content().string(containsString("Dịch vụ, thứ nhất")));
        mvc.perform(get(base+"Edit/"+id).with(cashier)).andExpect(status().isOk()).andExpect(content().string(containsString("DetailIds")));
        mvc.perform(post(base+"Edit/"+id).with(cashier).with(csrf()).param("PatientId",""+patient).param("RecordId",""+record)
                .param("ItemNames","Dịch vụ, thứ nhất").param("ItemTypes","Dịch vụ").param("ItemPrices","50000")
                .param("ItemQuantities","1").param("DetailIds",""+line).param("Status","Huy"))
                .andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT ItemID FROM dbo.InvoiceDetails WHERE InvDetailID=?",Integer.class,line)).isEqualTo(88);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.InvoiceDetails WHERE InvoiceID=?",Integer.class,id)).isOne();
        mvc.perform(get(base+"Delete/"+id).with(cashier)).andExpect(status().isOk()).andExpect(content().string(containsString("50.000")));
        mvc.perform(post(base+"Delete/"+id).with(cashier).with(csrf())).andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Invoices WHERE InvoiceID=?",Integer.class,id)).isZero();
    }

    private MockHttpServletRequestBuilder callback(String ref,String status,String amount) throws Exception {
        return paymentReturn("PaymentNotificationVnpay",ref,status,amount);
    }

    private MockHttpServletRequestBuilder paymentReturn(String route,String ref,String status,String amount) throws Exception {
        var fields=new TreeMap<>(Map.of("vnp_TxnRef",ref,"vnp_TmnCode","TESTONLY","vnp_ResponseCode",status,"vnp_TransactionStatus",status,"vnp_Amount",amount));
        var query=new StringJoiner("&");
        var request=get(BASE+route);
        fields.forEach((k,v)->{request.param(k,v);query.add(k+"="+v);});
        var mac=Mac.getInstance("HmacSHA512");
        mac.init(new SecretKeySpec("integration-test-only".getBytes(StandardCharsets.UTF_8),"HmacSHA512"));
        return request.param("vnp_SecureHash",HexFormat.of().formatHex(mac.doFinal(query.toString().getBytes(StandardCharsets.UTF_8))));
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"Tiền mặt","VNPay"})
    void rejectsCombinedReductionsAboveTotalBeforeCollection(String method) throws Exception {
        int id=invoice("Pending");
        String message="Tổng tiền BHYT và giảm giá không được vượt quá tổng giá trị hóa đơn.";
        mvc.perform(post(BASE+"ProcessPayment").with(cashier).with(csrf()).param("invoiceId",""+id)
                .param("paymentMethod",method).param("bhytAmount","200000").param("discountAmount","50001"))
                .andExpect(flash().attribute("error",message));
        assertThat(db.queryForObject("SELECT Status FROM dbo.Invoices WHERE InvoiceID=?",String.class,id)).isEqualTo("Pending");
        assertThat(db.queryForObject("SELECT PaymentDate FROM dbo.Invoices WHERE InvoiceID=?",java.sql.Timestamp.class,id)).isNull();
        mvc.perform(get(BASE+"Index").with(cashier).flashAttr("error",message))
                .andExpect(status().isOk()).andExpect(content().string(containsString(message)));
    }

    @Test void createAndEditRejectAnotherPatientsRecord() throws Exception {
        int id=invoice("Pending");
        int other=db.queryForObject("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES(?,'19800101',1)",Integer.class,name+" B");
        int record=db.queryForObject("SELECT RecordID FROM dbo.Invoices WHERE InvoiceID=?",Integer.class,id);
        int free=db.queryForObject("INSERT dbo.MedicalRecords(PatientID,DoctorID) OUTPUT inserted.RecordID SELECT PatientID,DoctorID FROM dbo.MedicalRecords WHERE RecordID=?",Integer.class,record);
        for (String action : List.of("Create","Edit/"+id)) {
            mvc.perform(post("/Admin/Invoice/"+action).with(cashier).with(csrf())
                    .param("PatientId",""+other).param("RecordId",""+(action.equals("Create")?free:record))
                    .param("Status","ChuaThanhToan").param("ItemNames","Khám").param("ItemQuantities","1").param("ItemPrices","150000"))
                    .andExpect(flash().attribute("error","Vui lòng chọn bệnh án của bệnh nhân lập hóa đơn."));
        }
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Invoices WHERE RecordID=?",Integer.class,free)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Invoices WHERE InvoiceID=? AND RecordID=? AND PatientID=? AND TotalAmount=250000",
                Integer.class,id,record,patient)).isOne();
    }

    @Test void invoiceEditRejectsExcessReductionBeforeChangingHeaderOrLines() throws Exception {
        int id=invoice("Pending");
        int record=db.queryForObject("SELECT RecordID FROM dbo.Invoices WHERE InvoiceID=?",Integer.class,id);
        int line=db.queryForObject("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemName,Quantity,UnitPrice) OUTPUT inserted.InvDetailID VALUES(?,N'Dịch vụ',N'Gốc',1,250000)",Integer.class,id);
        mvc.perform(post("/Admin/Invoice/Edit/"+id).with(cashier).with(csrf())
                .param("PatientId",""+patient).param("RecordId",""+record).param("Status","DaThanhToan")
                .param("BhytAmount","200000").param("DiscountAmount","50001").param("DetailIds",""+line)
                .param("ItemNames","Đã sửa").param("ItemQuantities","1").param("ItemPrices","250000"))
                .andExpect(flash().attribute("error","Tổng tiền BHYT và giảm giá không được vượt quá tổng giá trị hóa đơn."));
        assertThat(db.queryForObject("SELECT Status FROM dbo.Invoices WHERE InvoiceID=?",String.class,id)).isEqualTo("Pending");
        assertThat(db.queryForObject("SELECT ItemName FROM dbo.InvoiceDetails WHERE InvDetailID=?",String.class,line)).isEqualTo("Gốc");
        assertThat(db.queryForObject("SELECT TotalAmount FROM dbo.Invoices WHERE InvoiceID=?",java.math.BigDecimal.class,id))
                .isEqualByComparingTo("250000");
    }

    @Test void reportIncludesEmergencyAndEveryCollectibleLegacyDebtButExcludesDraftPaidCancelled() throws Exception {
        var admin=staff(Workspace.ADMIN);
        java.util.function.Supplier<java.math.BigDecimal> debt=()->{
            try { return (java.math.BigDecimal)mvc.perform(get("/Admin/FinancialReport").with(admin))
                    .andExpect(status().isOk()).andReturn().getModelAndView().getModel().get("totalUnpaid"); }
            catch(Exception ex) { throw new AssertionError(ex); }
        };
        var expected=debt.get();
        for(String state:com.benhvien.htttbenhvien.service.CashierBilling.DEBT_STATUSES) {
            int id=invoice(state);
            db.update("UPDATE dbo.Invoices SET BhytAmount=50000,DiscountAmount=10000 WHERE InvoiceID=?",id);
            expected=expected.add(new java.math.BigDecimal("190000"));
            assertThat(debt.get()).isEqualByComparingTo(expected);
        }
        for(String state:List.of("ChuaChot","Paid","DaThanhToan","Huy")) invoice(state);
        assertThat(debt.get()).isEqualByComparingTo(expected);
    }

    @Test void legacyReceiptWithNullPatientAmountIsRankedByReceivedAmount() throws Exception {
        int id=invoice("Paid");
        db.update("UPDATE dbo.Invoices SET PaymentDate='19990110',PatientAmount=NULL WHERE InvoiceID=?",id);
        int smaller=invoice("Paid");
        db.update("UPDATE dbo.Invoices SET PaymentDate='19990111',PatientAmount=10000 WHERE InvoiceID=?",smaller);
        var report=mvc.perform(get("/Admin/FinancialReport").with(staff(Workspace.ADMIN))
                .param("timeRange","custom_month").param("year","1999").param("month","1"))
                .andExpect(status().isOk()).andReturn().getModelAndView().getModel();
        var first=(Map<?,?>)((List<?>)report.get("topTransactions")).getFirst();
        assertThat(first.get("InvoiceID")).isEqualTo(id);
        assertThat((java.math.BigDecimal)first.get("patientAmount")).isEqualByComparingTo("250000");
        assertThat((java.math.BigDecimal)report.get("totalRevenue")).isEqualByComparingTo("260000");
    }

    @Test void paidInvoiceCannotBeReopenedOrDeletedToAllowAnotherCollection() throws Exception {
        int id=invoice("Paid");
        int record=db.queryForObject("SELECT RecordID FROM dbo.Invoices WHERE InvoiceID=?",Integer.class,id);
        mvc.perform(post("/Admin/Invoice/Edit/"+id).with(cashier).with(csrf())
                .param("RecordId",""+record).param("PatientId",""+patient).param("Status","ChuaThanhToan"))
                .andExpect(flash().attributeExists("error"));
        mvc.perform(post("/Admin/Invoice/Delete/"+id).with(cashier).with(csrf()))
                .andExpect(flash().attributeExists("error"));
        mvc.perform(payment(id,"Tiền mặt")).andExpect(flash().attributeExists("error"));
        assertThat(db.queryForObject("SELECT Status FROM dbo.Invoices WHERE InvoiceID=?",String.class,id)).isEqualTo("Paid");
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
        "ChuaThanhToan,Tiền khám,Khám nội tổng quát",
        "ChuaThanhToan,Dịch vụ,Xét nghiệm huyết học",
        "CapCuu_ChuaThanhToan,Dịch vụ,Dịch vụ cấp cứu"
    })
    void collectClinicalLineOnceAndPrint(String state,String type,String label) throws Exception {
        int id=invoice(state);
        db.update("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemName,Quantity,UnitPrice) VALUES(?,?,?,1,250000)",id,type,label);
        mvc.perform(get(BASE+"PrintInvoice").with(cashier).param("id",""+id))
                .andExpect(content().string(containsString("Phiếu báo thu")))
                .andExpect(content().string(containsString(label)));
        if(state.equals("CapCuu_ChuaThanhToan")) {
            String page=mvc.perform(get("/Admin/Invoice/Edit/"+id).with(cashier))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            assertThat(org.jsoup.Jsoup.parse(page).select("select[name=Status] option[selected]").val()).isEqualTo(state);
        }
        mvc.perform(payment(id,"Tiền mặt")).andExpect(flash().attributeExists("success"));
        mvc.perform(payment(id,"Tiền mặt")).andExpect(flash().attributeExists("error"));
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM dbo.Invoices i JOIN dbo.InvoiceDetails d ON i.InvoiceID=d.InvoiceID
                WHERE i.InvoiceID=? AND i.Status='DaThanhToan' AND i.PaymentDate IS NOT NULL
                AND i.PatientAmount=190000 AND i.PaymentMethod=N'Tiền mặt' AND d.ItemType=? AND d.ItemName=?
                """,Integer.class,id,type,label)).isOne();
        mvc.perform(get(BASE+"PrintInvoice").with(cashier).param("id",""+id))
                .andExpect(content().string(containsString("Biên lai thu tiền")))
                .andExpect(content().string(containsString(label)))
                .andExpect(content().string(containsString("190.000")));
    }

    @Test void unpaidInvoiceHasNoCollectionDateAndPartialEditPreservesLines() throws Exception {
        int setup=invoice("ChuaChot");
        int record=db.queryForObject("SELECT RecordID FROM dbo.Invoices WHERE InvoiceID=?",Integer.class,setup);
        db.update("DELETE dbo.Invoices WHERE InvoiceID=?",setup);
        mvc.perform(post("/Admin/Invoice/Create").with(cashier).with(csrf())
                .param("PatientId",""+patient).param("RecordId",""+record).param("ItemNames","Khám")
                .param("ItemTypes","Tiền khám").param("ItemPrices","12500").param("ItemQuantities","2"))
                .andExpect(flash().attributeExists("success"));
        int id=db.queryForObject("SELECT InvoiceID FROM dbo.Invoices WHERE RecordID=? AND PaymentDate IS NULL",Integer.class,record);
        int line=db.queryForObject("SELECT InvDetailID FROM dbo.InvoiceDetails WHERE InvoiceID=?",Integer.class,id);
        for(String title:List.of("  ","Khám")) {
            var request=post("/Admin/Invoice/Edit/"+id).with(cashier).with(csrf())
                    .param("PatientId",""+patient).param("RecordId",""+record).param("DetailIds",""+line)
                    .param("ItemNames",title).param("ItemQuantities","2");
            if(title.isBlank()) request.param("ItemPrices","12500");
            mvc.perform(request).andExpect(flash().attributeExists("error"));
        }
        assertThat(db.queryForObject("SELECT Quantity*UnitPrice FROM dbo.InvoiceDetails WHERE InvDetailID=?",Integer.class,line)).isEqualTo(25000);
        db.update("UPDATE dbo.Invoices SET PaymentDate='19990101' WHERE InvoiceID=?",id);
        mvc.perform(post("/Admin/Invoice/Edit/"+id).with(cashier).with(csrf()).param("PatientId",""+patient)
                .param("RecordId",""+record).param("Status","DaThanhToan").param("DetailIds",""+line)
                .param("ItemTypes","Tiền khám").param("ItemNames","Khám").param("ItemQuantities","2").param("ItemPrices","12500"))
                .andExpect(flash().attributeExists("success"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Invoices WHERE InvoiceID=? AND PatientAmount=25000 AND PaymentDate>=DATEADD(minute,-1,GETDATE())",Integer.class,id)).isOne();
    }

    @Test void reportSeriesAndMethodsMatchSqlByPeriod() throws Exception {
        for(int day:new int[]{1,29}){
            int id=invoice("Paid");
            db.update("UPDATE dbo.Invoices SET PaymentDate=DATEFROMPARTS(2000,2,?), PaymentMethod=?,PatientAmount=? WHERE InvoiceID=?",
                    day,day==1?"Tiền mặt":"Thẻ",day*1000,id);
        }
        var report=mvc.perform(get("/Admin/FinancialReport").with(staff(Workspace.ACCOUNTING))
                .param("timeRange","custom_month").param("year","2000").param("month","2"))
                .andExpect(status().isOk()).andReturn().getModelAndView().getModel();
        var data=(List<?>)report.get("chartData");
        assertThat(data).hasSize(29);
        for(int day=1;day<=29;day++)
            assertThat(((Number)data.get(day-1)).intValue()).isEqualTo(day==1||day==29?day*1000:0);
        var labels=(List<?>)report.get("pieLabels");
        var amounts=(List<?>)report.get("pieData");
        assertThat(labels).hasSize(2);
        assertThat(((Number)amounts.get(labels.indexOf("Tiền mặt"))).intValue()).isEqualTo(1000);
        assertThat(((Number)amounts.get(labels.indexOf("Thẻ"))).intValue()).isEqualTo(29000);
        assertThat(((Number)report.get("totalRevenue")).intValue()).isEqualTo(30000);
        assertThat(report.get("totalTransactions")).isEqualTo(2);
    }

    @Test void onlyAttendingDoctorCanPrintThePatientsInvoice() throws Exception {
        int invoiceId = invoice("ChuaThanhToan");
        int attending = db.queryForObject("""
                SELECT r.DoctorID FROM dbo.Invoices i JOIN dbo.MedicalRecords r ON r.RecordID=i.RecordID
                WHERE i.InvoiceID=?
                """, Integer.class, invoiceId);
        java.util.function.IntFunction<RequestPostProcessor> physician = id -> authentication(
                UsernamePasswordAuthenticationToken.authenticated(new HospitalPrincipal(1,id,null,name,Workspace.DOCTOR),
                        null, AuthorityUtils.createAuthorityList("ROLE_DOCTOR")));
        String path = BASE + "PrintInvoice/" + invoiceId;
        mvc.perform(get(path).with(physician.apply(attending + 1))).andExpect(status().isNotFound());
        var page = mvc.perform(get(path).with(physician.apply(attending))).andExpect(status().isOk())
                .andExpect(model().attribute("isPaid", false)).andReturn().getModelAndView().getModel();
        var header = (InvoicePrint.Header) page.get("invoice");
        assertThat(header.InvoiceId()).isEqualTo(invoiceId);
        assertThat(header.FullName()).isEqualTo(name);
        assertThat(header.TotalAmount()).isEqualByComparingTo("250000");
    }

    @Test void allTimeReportIncludesThePatientShareAndOnlyCountsThePaymentOnce() throws Exception {
        var before = allTimeReport();
        int id = invoice("ChuaThanhToan");
        mvc.perform(payment(id, "Tiền mặt")).andExpect(flash().attributeExists("success"));
        mvc.perform(payment(id, "Tiền mặt")).andExpect(flash().attributeExists("error"));
        var after = allTimeReport();
        assertThat((BigDecimal)after.get("totalRevenue"))
                .isEqualByComparingTo(((BigDecimal)before.get("totalRevenue")).add(new BigDecimal("190000")));
        assertThat((BigDecimal)after.get("totalDiscount"))
                .isEqualByComparingTo(((BigDecimal)before.get("totalDiscount")).add(new BigDecimal("60000")));
        assertThat(after.get("totalTransactions")).isEqualTo((int)before.get("totalTransactions") + 1);
        assertThat(after).doesNotContainKeys("previousPeriod", "previousRevenue");
    }

    private Map<String,Object> allTimeReport() throws Exception {
        return mvc.perform(get("/Admin/FinancialReport/Index").with(staff(Workspace.ACCOUNTING))
                        .param("timeRange", "all_time"))
                .andExpect(status().isOk()).andReturn().getModelAndView().getModel();
    }

    @Test void cashierGroupsMultipleLinesWithoutMultiplyingRevenueOrDroppingEmptyInvoices() throws Exception {
        var before = deskTotals();
        int paid = invoice("ChuaThanhToan");
        for (int price : new int[]{100000, 150000}) {
            db.update("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemName,Quantity,UnitPrice) VALUES(?,N'Khác',?,1,?)",
                    paid, name, price);
        }
        mvc.perform(payment(paid, "Tiền mặt")).andExpect(flash().attributeExists("success"));
        invoice("CapCuu_ChuaThanhToan");
        var after = deskTotals();
        assertThat(after.get("TotalPaidCount")).isEqualTo((int)before.get("TotalPaidCount") + 1);
        assertThat(after.get("TotalEmergencyCount")).isEqualTo((int)before.get("TotalEmergencyCount") + 1);
        assertThat((BigDecimal)after.get("TotalRevenueToday"))
                .isEqualByComparingTo(((BigDecimal)before.get("TotalRevenueToday")).add(new BigDecimal("190000")));
        assertThat((BigDecimal)after.get("TotalEmergencyAmount"))
                .isEqualByComparingTo(((BigDecimal)before.get("TotalEmergencyAmount")).add(new BigDecimal("250000")));
    }

    private Map<String,Object> deskTotals() throws Exception {
        return mvc.perform(get(BASE + "Index").with(cashier))
                .andExpect(status().isOk()).andReturn().getModelAndView().getModel();
    }
}
