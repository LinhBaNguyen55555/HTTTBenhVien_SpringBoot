package com.benhvien.htttbenhvien.service;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PrescriptionPayments {
    private final JdbcClient db;
    private final boolean enabled;

    public PrescriptionPayments(JdbcClient db, @Value("${hospital.separate-prescription-payments:false}") boolean enabled) {
        this.db=db;
        this.enabled=enabled;
    }

    public boolean enabled() { return enabled; }

    @Transactional(propagation=Propagation.MANDATORY)
    public void open(int rx,int invoice) {
        if (!enabled || db.sql("INSERT dbo.PrescriptionPayments(PrescriptionID,InvoiceID) VALUES(?,?)")
                .param(rx).param(invoice).update()!=1) throw mismatch();
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public boolean pending(int rx,int invoice) {
        if(!enabled) return false;
        var rows=db.sql("SELECT InvoiceID,PaymentDate FROM dbo.PrescriptionPayments WITH(UPDLOCK,HOLDLOCK) WHERE PrescriptionID=?")
                .param(rx).query().listOfRows();
        if(rows.isEmpty()) return false;
        var row=rows.getFirst();
        if(!Integer.valueOf(invoice).equals(row.get("InvoiceID")) || row.get("PaymentDate")!=null) throw mismatch();
        return true;
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public void cancel(int rx,int invoice) {
        if (!enabled || db.sql("DELETE dbo.PrescriptionPayments WHERE PrescriptionID=? AND InvoiceID=? AND PaymentDate IS NULL")
                .param(rx).param(invoice).update()!=1) throw mismatch();
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public boolean collected(int rx,int invoice) {
        if(!enabled) return false;
        var rows=db.sql("SELECT InvoiceID,PaymentDate FROM dbo.PrescriptionPayments WITH(UPDLOCK,HOLDLOCK) WHERE PrescriptionID=?")
                .param(rx).query().listOfRows();
        if(rows.isEmpty()) return false;
        if(!Integer.valueOf(invoice).equals(rows.getFirst().get("InvoiceID"))) throw mismatch();
        return rows.getFirst().get("PaymentDate")!=null;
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
        int changed=db.sql("""
            UPDATE dbo.PrescriptionPayments SET PaymentDate=SYSDATETIME(),PaymentMethod=?,
                CollectedBy=?,TotalAmount=? WHERE PrescriptionID=? AND InvoiceID=? AND PaymentDate IS NULL
            """).param(method).param(employee).param(amount).param(rx).param(invoice).update();
        if(changed!=1) throw mismatch();
        for(var line:lines) {
            if(db.sql("""
                    INSERT dbo.PrescriptionPaymentDetails(PrescriptionID,MedicineID,MedicineName,Quantity,UnitPrice)
                    VALUES(?,?,?,?,?)
                    """).param(rx).param(line.get("MedicineID")).param(line.get("MedicineName"))
                    .param(line.get("Quantity")).param(line.get("Price")).update()!=1) throw mismatch();
        }
    }

    public void decorate(List<Map<String,Object>> orders) {
        if(!enabled || orders.isEmpty()) return;
        var indexed=new HashMap<Integer,Map<String,Object>>();
        for(var row:orders) indexed.put((int)row.get("id"),row);
        // Limit each request to fewer than SQL Server's parameter limit.
        var ids=new ArrayList<>(indexed.keySet());
        for(int start=0;start<ids.size();start+=1000) {
            var payments=db.sql("""
                SELECT pp.PrescriptionID,pp.InvoiceID,pp.PaymentDate,pp.TotalAmount
                FROM dbo.PrescriptionPayments pp WHERE pp.PrescriptionID IN (:ids)
                """).param("ids",ids.subList(start,Math.min(start+1000,ids.size()))).query().listOfRows();
            for(var payment:payments) {
                var row=indexed.get(payment.get("PrescriptionID"));
                row.put("paid",-1);
                if (!payment.get("InvoiceID").equals(row.get("InvoiceID")) ||
                    !row.get("PatientID").equals(row.get("invoicePatient")) ||
                    !DoctorBilling.PAID.contains(Objects.toString(row.get("invoiceStatus"),""))) continue;
                row.put("supplement",true);
                boolean paid=payment.get("PaymentDate")!=null;
                row.put("paid",paid?1:0);
                if(paid) {
                    row.put("amount",payment.get("TotalAmount"));
                    row.put("receiptDate",payment.get("PaymentDate"));
                }
            }
        }
    }

    public List<Map<String,Object>> receiptLines(int rx) {
        if(!enabled) return List.of();
        return db.sql("""
            SELECT l.PrescriptionID,l.MedicineID,l.MedicineName,l.Quantity,l.UnitPrice Price,
                   l.Quantity*l.UnitPrice lineTotal,l.Quantity*l.UnitPrice amount,d.Dosage,m.Unit,m.MedicineCode
            FROM dbo.PrescriptionPaymentDetails l
            JOIN dbo.PrescriptionPayments pp ON pp.PrescriptionID=l.PrescriptionID
            JOIN dbo.Medicines m ON m.MedicineID=l.MedicineID
            LEFT JOIN dbo.PrescriptionDetails d ON d.PrescriptionID=l.PrescriptionID AND d.MedicineID=l.MedicineID
            WHERE pp.PaymentDate IS NOT NULL AND l.PrescriptionID=? ORDER BY l.MedicineID
            """).param(rx).query().listOfRows();
    }

    public Set<Integer> openPrescriptions(int invoice) {
        if(!enabled) return Set.of();
        return Set.copyOf(db.sql("SELECT PrescriptionID FROM dbo.PrescriptionPayments WHERE InvoiceID=? AND PaymentDate IS NULL")
                .param(invoice).query(Integer.class).list());
    }

    public boolean linked(int invoice) {
        return enabled && db.sql("SELECT COUNT(*) FROM dbo.PrescriptionPayments WITH(UPDLOCK,HOLDLOCK) WHERE InvoiceID=?")
                .param(invoice).query(Integer.class).single()>0;
    }

    static IllegalArgumentException mismatch() {
        return new IllegalArgumentException("Vui lòng đối chiếu phiếu thu tiền thuốc tại nhà thuốc.");
    }
}
