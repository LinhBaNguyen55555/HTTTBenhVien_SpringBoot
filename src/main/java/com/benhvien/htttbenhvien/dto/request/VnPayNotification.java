package com.benhvien.htttbenhvien.dto.request;

import java.util.Map;

/** Values passed to the ledger only after VNPay signature and merchant verification. */
public record VnPayNotification(String reference, String amount, String responseCode, String status,
                                String providerNumber, String payDate) {
    public static VnPayNotification from(Map<String,String> fields) {
        return new VnPayNotification(fields.get("vnp_TxnRef"), fields.get("vnp_Amount"),
                fields.getOrDefault("vnp_ResponseCode", ""), fields.get("vnp_TransactionStatus"),
                fields.getOrDefault("vnp_TransactionNo", ""), fields.getOrDefault("vnp_PayDate", ""));
    }

    @Override public String toString() { return "VnPayNotification[redacted]"; }
}
