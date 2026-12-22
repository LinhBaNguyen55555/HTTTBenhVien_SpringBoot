package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.repository.PrescriptionPaymentRepository;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PrescriptionPayments {
    private final PrescriptionPaymentRepository repository;
    private final boolean enabled;

    public PrescriptionPayments(PrescriptionPaymentRepository repository, @Value("${hospital.separate-prescription-payments:false}") boolean enabled) {
        this.repository=repository;
        this.enabled=enabled;
    }

    public boolean enabled() { return enabled; }

    @Transactional(propagation=Propagation.MANDATORY)
    public void open(int rx,int invoice) {
        if (!enabled || repository.open(rx, invoice)!=1) throw mismatch();
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public boolean pending(int rx,int invoice) {
        if(!enabled) return false;
        var rows=repository.lock(rx);
        if(rows.isEmpty()) return false;
        var row=rows.getFirst();
        if(invoice != row.InvoiceID() || row.PaymentDate() != null) throw mismatch();
        return true;
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public void cancel(int rx,int invoice) {
        if (!enabled || repository.cancel(rx, invoice)!=1) throw mismatch();
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public boolean collected(int rx,int invoice) {
        if(!enabled) return false;
        var rows=repository.lock(rx);
        if(rows.isEmpty()) return false;
        if(invoice != rows.getFirst().InvoiceID()) throw mismatch();
        return rows.getFirst().PaymentDate()!=null;
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public void settle(int rx,int invoice,int employee,BigDecimal amount,List<Map<String,Object>> lines) {
        settleReceipt(rx,invoice,employee,amount,lines,"Tiền mặt tại nhà thuốc");
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public void settleVnpay(int rx,int invoice,int employee,BigDecimal amount,List<Map<String,Object>> lines) {
        settleReceipt(rx,invoice,employee,amount,lines,"VNPay");
    }

    private void settleReceipt(int rx,int invoice,int employee,BigDecimal amount,List<Map<String,Object>> lines,String method) {
        if(!enabled || lines.isEmpty() || amount.signum()<0 || amount.precision()-amount.scale()>16) throw mismatch();
        int changed=repository.settle(method, employee, amount, rx, invoice);
        if(changed!=1) throw mismatch();
        for(var line:lines) {
            if(repository.insertLine(rx, line)!=1) throw mismatch();
        }
    }

    public void decorate(List<Map<String,Object>> orders) {
        if(!enabled || orders.isEmpty()) return;
        var indexed=new HashMap<Integer,Map<String,Object>>();
        for(var row:orders) indexed.put((int)row.get("id"),row);
        // Limit each request to fewer than SQL Server's parameter limit.
        var ids=new ArrayList<>(indexed.keySet());
        for(int start=0;start<ids.size();start+=1000) {
            var payments=repository.findByPrescriptions(ids.subList(start, Math.min(start + 1000, ids.size())));
            for(var payment:payments) {
                var row=indexed.get(payment.PrescriptionID());
                row.put("paid",-1);
                if (!Objects.equals(payment.InvoiceID(), row.get("InvoiceID")) ||
                    !row.get("PatientID").equals(row.get("invoicePatient")) ||
                    !DoctorBilling.PAID.contains(Objects.toString(row.get("invoiceStatus"),""))) continue;
                row.put("supplement",true);
                boolean paid=payment.PaymentDate()!=null;
                row.put("paid",paid?1:0);
                if(paid) {
                    row.put("amount",payment.TotalAmount());
                    row.put("receiptDate",payment.PaymentDate());
                }
            }
        }
    }

    public List<Map<String,Object>> receiptLines(int rx) {
        if(!enabled) return List.of();
        return repository.receiptLines(rx);
    }

    public Set<Integer> openPrescriptions(int invoice) {
        if(!enabled) return Set.of();
        return Set.copyOf(repository.openPrescriptions(invoice));
    }

    public boolean linked(int invoice) {
        return enabled && repository.linkedCount(invoice)>0;
    }

    static IllegalArgumentException mismatch() {
        return new IllegalArgumentException("Vui lòng đối chiếu phiếu thu tiền thuốc tại nhà thuốc.");
    }
}
