package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.repository.VnPayRepository;
import com.benhvien.htttbenhvien.repository.PaymentLedgerRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class VnPayCallbackTests {
    private final JdbcClient db=mock(JdbcClient.class,RETURNS_DEEP_STUBS);
    private final VnPayService service=new VnPayService(new VnPayRepository(db),"TESTONLY","test-secret",
            "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html","http://localhost:8081/test-return",
            new PaymentLedger(new PaymentLedgerRepository(db), null, false));

    private Map<String,Object> invoice(String status) {
        var row=new HashMap<String,Object>();
        row.put("Status",status);row.put("Notes","");row.put("total",new BigDecimal("250000"));
        row.put("due",new BigDecimal("190000"));row.put("BhytAmount",new BigDecimal("50000"));
        row.put("DiscountAmount",new BigDecimal("10000"));return row;
    }

    private Map<String,String[]> callback(String code,String amount) throws Exception {
        var fields=new TreeMap<String,String>();
        fields.put("vnp_TxnRef","BV7X0123456789abcdef0123456789abcdef");fields.put("vnp_TmnCode","TESTONLY");
        fields.put("vnp_ResponseCode",code);fields.put("vnp_TransactionStatus",code);fields.put("vnp_Amount",amount);
        var data=new StringJoiner("&");
        fields.forEach((key,value)->data.add(key+"="+value));
        var mac=Mac.getInstance("HmacSHA512");
        mac.init(new SecretKeySpec("test-secret".getBytes(StandardCharsets.UTF_8),"HmacSHA512"));
        var result=new HashMap<String,String[]>();fields.forEach((key,value)->result.put(key,new String[]{value}));
        result.put("vnp_SecureHash",new String[]{HexFormat.of().formatHex(mac.doFinal(data.toString().getBytes(StandardCharsets.UTF_8)))});
        return result;
    }

    @Test void duplicateCallbackUpdatesInvoiceOnlyOnce() throws Exception {
        when(db.sql(startsWith("SELECT Status,Notes")).param(7).query().listOfRows())
                .thenReturn(List.of(invoice("Pending")),List.of(invoice("Paid")));
        var input=callback("00","19000000");
        assertThat(service.settle(input)).containsEntry("RspCode","00");
        assertThat(service.settle(input)).containsEntry("RspCode","02");
        verify(db,times(1)).sql(startsWith("UPDATE dbo.Invoices SET Status="));
    }

    @ParameterizedTest
    @ValueSource(strings={"24","99"})
    void failedOrCancelledPaymentDoesNotWriteInvoice(String code) throws Exception {
        when(db.sql(startsWith("SELECT Status,Notes")).param(7).query().listOfRows()).thenReturn(List.of(invoice("Pending")));
        assertThat(service.settle(callback(code,"19000000"))).containsEntry("RspCode","99");
        verify(db,never()).sql(startsWith("UPDATE"));
    }

    @Test void signedAmountMismatchDoesNotWriteInvoice() throws Exception {
        when(db.sql(startsWith("SELECT Status,Notes")).param(7).query().listOfRows()).thenReturn(List.of(invoice("Pending")));
        assertThat(service.settle(callback("00","1"))).containsEntry("RspCode","04");
        verify(db,never()).sql(startsWith("UPDATE"));
    }

    @Test void invalidSignatureDoesNotReadOrWriteInvoice() throws Exception {
        var input=callback("00","19000000");input.put("vnp_SecureHash",new String[]{"0".repeat(128)});
        assertThat(service.settle(input)).containsEntry("RspCode","97");
        verifyNoInteractions(db);
    }

    @Test void inconsistentLegacyReductionsCannotBeConfirmedBySignedCallback() throws Exception {
        var row=invoice("Pending");row.put("BhytAmount",new BigDecimal("250001"));
        when(db.sql(startsWith("SELECT Status,Notes")).param(7).query().listOfRows()).thenReturn(List.of(row));
        assertThat(service.settle(callback("00","19000000"))).containsEntry("RspCode","04");
        verify(db,never()).sql(startsWith("UPDATE"));
    }
}