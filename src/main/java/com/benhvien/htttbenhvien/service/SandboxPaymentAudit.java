package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.repository.DatabaseStatusRepository;
import jakarta.annotation.PostConstruct;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Test-only audit: no query strings, keys, card data or patient names. */
@Component
@Profile("vnpay-sandbox")
public class SandboxPaymentAudit {
    private static final Logger LOG=LoggerFactory.getLogger(SandboxPaymentAudit.class);
    private final DatabaseStatusRepository repository;
    public SandboxPaymentAudit(DatabaseStatusRepository repository){this.repository=repository;}
    @PostConstruct
    void verifyDatabase(){
        if(!"HTTTBENHVIEN_SPRING_TEST".equalsIgnoreCase(repository.databaseName()))
            throw new IllegalStateException("VNPay Sandbox profile requires HTTTBENHVIEN_SPRING_TEST.");
    }
    public void record(String transport,String rawRef,Map<String,String> result){
        String ref=rawRef!=null && rawRef.matches("(?:BV|RX)[1-9][0-9]{0,9}X[0-9a-f]{32}(?:B[0-9]{1,18}D[0-9]{1,18})?")?rawRef:"unregistered";
        String code=result.getOrDefault("RspCode","99");
        if(!code.matches("[0-9]{2}"))code="99";
        LOG.info("SANDBOX_VNPAY_AUDIT transport={} ref={} rsp={}",transport,ref,code);
    }
}
