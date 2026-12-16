package com.benhvien.htttbenhvien;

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
}
