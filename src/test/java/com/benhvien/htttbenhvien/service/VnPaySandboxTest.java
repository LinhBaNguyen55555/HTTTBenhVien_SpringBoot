package com.benhvien.htttbenhvien.service;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CHECK_VNPAY_SANDBOX",matches="true")
class VnPaySandboxTest {
    @Test void openSandboxPaymentPageWithoutCharging() throws Exception {
        String gateway="https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";
        var service=new VnPayService(null,System.getenv("VNPAY_TMN_CODE"),System.getenv("VNPAY_HASH_SECRET"),
                gateway,"http://localhost:8081/Admin/CashierWorkspace/PaymentCallbackVnpay");
        // Deliberately unmatchable against hospital invoice references. No patient or invoice lookup.
        String ref="TEST"+UUID.randomUUID().toString().replace("-","");
        String link=ReflectionTestUtils.invokeMethod(service,"paymentUrl",0,new BigDecimal("10000"),"127.0.0.1",ref);
        var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(12))
                .cookieHandler(new java.net.CookieManager()).followRedirects(HttpClient.Redirect.NEVER).build();
        URI current=URI.create(link);
        for(int i=0;i<6;i++){
            assertTrue("https".equals(current.getScheme()) && "sandbox.vnpayment.vn".equals(current.getHost()));
            var result=client.send(HttpRequest.newBuilder(current).GET().timeout(Duration.ofSeconds(20)).build(),HttpResponse.BodyHandlers.ofString());
            System.out.println("Sandbox HTTP "+result.statusCode()+" path "+current.getPath().replaceAll("[a-zA-Z0-9]{16,}","..."));
            if(result.statusCode()/100==3) {
                current=current.resolve(result.headers().firstValue("location").orElseThrow());
                if(current.getPath().toLowerCase().contains("error")) {
                    var code=java.util.regex.Pattern.compile("(?i)(?:^|&)code=([0-9]{1,4})").matcher(String.valueOf(current.getQuery()));
                    fail("Sandbox rejected checkout, code "+(code.find()?code.group(1):"unknown"));
                }
                continue;
            }
            assertEquals(200,result.statusCode());
            var html=org.jsoup.Jsoup.parse(result.body());
            var text=html.text();
            boolean payment=text.matches("(?is).*(phương thức thanh toán|ngân hàng|thanh toán qua|payment method|ATM|VNPAY-QR).*");
            boolean amount=text.matches("(?s).*10[., ]?000.*");
            System.out.println("Sandbox payment methods="+payment+" amount="+amount);
            assertTrue(payment && amount);
            return;
        }
        fail("Checkout did not resolve");
    }
}
