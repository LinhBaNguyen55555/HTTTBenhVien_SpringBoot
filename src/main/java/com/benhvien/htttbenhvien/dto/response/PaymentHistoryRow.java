package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;

public record PaymentHistoryRow(String TxnRef, String ProviderTransactionNo, Integer InvoiceID,
                                String Kind, Integer TargetPrescriptionID, String FullName, BigDecimal Amount,
                                String Status, String displayStatus, String created, String completed,
                                String Message, String ResponseCode) {
    @Override public String toString() { return "PaymentHistoryRow[redacted]"; }
}
