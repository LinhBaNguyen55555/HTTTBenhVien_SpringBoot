package com.benhvien.htttbenhvien.service;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MultiValueMap;

@Service
public class InvoiceService {
    private final JdbcClient db;
    @org.springframework.beans.factory.annotation.Value("${hospital.payment-ledger-enabled:false}")
    private boolean ledgerEnabled;
    private static final String SELECT = """
            SELECT i.*, p.FullName,
                   CASE WHEN i.Status IN (:paid) THEN 'DaThanhToan'
                        WHEN i.Status IN (:unpaid) THEN 'ChuaThanhToan'
                        ELSE i.Status END displayStatus,
                   CASE WHEN i.Status IN (:paid) THEN FORMAT(i.PaymentDate,'dd/MM/yyyy HH:mm') END date,
                   CASE WHEN i.Status IN (:paid) THEN CONVERT(char(10),i.PaymentDate,103) END shortDate
            FROM dbo.Invoices i LEFT JOIN dbo.Patients p ON p.PatientID=i.PatientID
            """;

    private final PrescriptionPayments payments;
    public InvoiceService(JdbcClient db,PrescriptionPayments payments) { this.db=db; this.payments=payments; }

    private JdbcClient.StatementSpec select(String clause) {
        return db.sql(SELECT + clause)
                .param("paid", DoctorBilling.PAID)
                .param("unpaid", DoctorBilling.UNPAID);
    }

    public List<Map<String,Object>> find(String search,String status) {
        Set<String> matches = switch (status) {
            case "DaThanhToan" -> DoctorBilling.PAID;
            case "ChuaThanhToan" -> DoctorBilling.UNPAID;
            default -> Set.of(status);
        };
        return select("""
                WHERE (:s='' OR CHARINDEX(:s,p.FullName)>0 OR CHARINDEX(:s,CONVERT(varchar(20),i.InvoiceID))>0)
                AND (:allStatuses=1 OR i.Status IN (:statuses)) ORDER BY i.PaymentDate DESC,i.InvoiceID DESC
                """).param("s",search).param("allStatuses",status.isEmpty()?1:0)
                .param("statuses",matches).query().listOfRows();
    }

    public Map<String,Object> invoice(int id) {
        return select(" WHERE i.InvoiceID=:id").param("id",id).query().listOfRows().stream()
                 .findFirst().orElseThrow(DoctorVisitService::missing);
    }

    public List<Map<String,Object>> lines(int id) {
        return db.sql("SELECT *,COALESCE(UnitPrice,0)*COALESCE(Quantity,0) amount FROM dbo.InvoiceDetails WHERE InvoiceID=? ORDER BY InvDetailID")
                 .param(id).query().listOfRows();
    }

    public Map<String,Object> options() {
        return Map.of("patients",db.sql("SELECT PatientID,FullName label FROM dbo.Patients ORDER BY FullName").query().listOfRows(),
                      "records",db.sql("""
                              SELECT r.RecordID,CONCAT(N'BA #',r.RecordID,' - ',p.FullName) label
                              FROM dbo.MedicalRecords r JOIN dbo.Patients p ON r.PatientID=p.PatientID ORDER BY r.RecordID DESC
                              """).query().listOfRows());
    }

    private boolean lock(int id) {
        var rows=db.sql("SELECT InvoiceID,Status FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE InvoiceID=?")
                  .param(id).query().listOfRows();
        if(rows.isEmpty()) return false;
        if(payments.linked(id))
            throw new IllegalArgumentException("Hóa đơn đã liên kết với phiếu thu thuốc phát sinh. Vui lòng giữ nguyên hóa đơn gốc.");
        if(DoctorBilling.PAID.contains(Objects.toString(rows.getFirst().get("Status"),"")))
            throw new IllegalArgumentException("Hóa đơn đã thanh toán không được sửa hoặc xóa. Vui lòng đối soát với thu ngân.");
        if(ledgerEnabled && db.sql("SELECT COUNT(*) FROM dbo.PaymentTransactions WHERE InvoiceID=?").param(id).query(Integer.class).single()>0)
            throw new IllegalArgumentException("Hóa đơn có lịch sử giao dịch VNPay. Vui lòng đối soát, không sửa hoặc xóa trực tiếp.");
        return true;
    }
    private static String at(List<String> values,int idx,String fallback) {
        return idx<values.size() && !values.get(idx).isBlank() ? values.get(idx) : fallback;
    }

    private static BigDecimal money(String input) {
        var amount=input==null || input.isBlank()?BigDecimal.ZERO:new BigDecimal(input);
        if (amount.signum()<0 || amount.stripTrailingZeros().scale()>2 || amount.compareTo(BigDecimal.TEN.pow(16))>=0)
            throw new IllegalArgumentException("Số tiền không hợp lệ.");
        return amount;
    }

    @Transactional
    public int save(Integer id,MultiValueMap<String,String> form) {
        if (id!=null && !lock(id)) throw DoctorVisitService.missing();
        String record=form.getFirst("RecordId"),patient=form.getFirst("PatientId");
        if (record==null || record.isBlank() || patient==null || patient.isBlank() ||
            db.sql("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE RecordID=TRY_CONVERT(int,?) AND PatientID=TRY_CONVERT(int,?)")
              .param(record).param(patient).query(Integer.class).single()!=1)
            throw new IllegalArgumentException("Vui lòng chọn bệnh án của bệnh nhân lập hóa đơn.");
        var existing=db.sql("SELECT InvoiceID FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE RecordID=?").param(record).query(Integer.class).list();
        if (!existing.isEmpty() && !Objects.equals(existing.getFirst(),id))
            throw new IllegalArgumentException("Bệnh án này đã có hóa đơn.");
        var insurance=money(form.getFirst("BhytAmount"));
        var discount=money(form.getFirst("DiscountAmount"));
        String method=at(form.getOrDefault("PaymentMethod",List.of()),0,"Tiền mặt");
        String status=at(form.getOrDefault("Status",List.of()),0,"ChuaThanhToan");
        List<String> names=form.getOrDefault("ItemNames",List.of());
        List<String> quantities=form.getOrDefault("ItemQuantities",List.of()), prices=form.getOrDefault("ItemPrices",List.of());
        if (!Set.of("ChuaThanhToan","DaThanhToan","Huy","ChuaChot","CapCuu_ChuaThanhToan").contains(status))
            throw new IllegalArgumentException("Trạng thái hóa đơn không hợp lệ.");
        if (!Set.of("Tiền mặt","Thẻ","Chuyển khoản").contains(method))
            throw new IllegalArgumentException("Vui lòng thực hiện thanh toán trực tuyến tại quầy thu ngân.");
        List<String> lineIds=form.getOrDefault("DetailIds",List.of());
        List<String> lineTypes=form.getOrDefault("ItemTypes",List.of());
        if (names.isEmpty() || quantities.size()!=names.size() || prices.size()!=names.size()
                || (!lineTypes.isEmpty() && lineTypes.size()!=names.size())
                || (id!=null && lineIds.size()!=names.size()))
            throw new IllegalArgumentException("Vui lòng kiểm tra các dòng chi tiết hóa đơn.");
        var total=BigDecimal.ZERO;
        for (int i=0;i<names.size();i++) {
            if (names.get(i).isBlank() || quantities.get(i).isBlank() || prices.get(i).isBlank())
                throw new IllegalArgumentException("Cần nhập đủ tên, số lượng và đơn giá.");
            int qty=Integer.parseInt(at(quantities,i,"1"));
            if (qty<=0) throw new IllegalArgumentException("Số lượng phải lớn hơn 0.");
            total=total.add(money(at(prices,i,"0")).multiply(BigDecimal.valueOf(qty)));
        }
        var due=CashierBilling.amountDue(total,insurance,discount);
        var data=new HashMap<String,Object>();
        data.put("patient",patient);data.put("record",record);data.put("insurance",insurance);data.put("discount",discount);
        data.put("method",method);data.put("status",status);data.put("notes",form.getFirst("Notes"));
        var previous=new HashSet<Integer>();
        if (id==null) {
            id=db.sql("""
                    INSERT dbo.Invoices(PatientID,RecordID,BhytAmount,DiscountAmount,PaymentMethod,Status,Notes,PaymentDate)
                    OUTPUT inserted.InvoiceID VALUES(:patient,:record,:insurance,:discount,:method,:status,:notes,CASE WHEN :status='DaThanhToan' THEN GETDATE() END)
                    """).params(data).query(Integer.class).single();
        } else {
            db.sql("""
                   UPDATE dbo.Invoices SET PatientID=:patient,RecordID=:record,BhytAmount=:insurance,DiscountAmount=:discount,
                   PaymentMethod=:method,Status=:status,Notes=:notes,
                   PaymentDate=CASE WHEN :status='DaThanhToan' THEN GETDATE() END
                   WHERE InvoiceID=:id
                   """).params(data).param("id",id).update();
            previous.addAll(db.sql("SELECT InvDetailID FROM dbo.InvoiceDetails WHERE InvoiceID=?").param(id).query(Integer.class).list());
        }

        for (int i=0;i<names.size();i++) {
            String type=at(lineTypes,i,"Khác"),lineId=at(lineIds,i,"");
            int qty=Integer.parseInt(at(quantities,i,"1"));
            if (qty<=0) throw new IllegalArgumentException("Số lượng phải lớn hơn 0.");
            var price=money(at(prices,i,"0"));

            if (lineId.isEmpty()) {
                db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemName,Quantity,UnitPrice) VALUES(?,?,?,?,?)")
                  .param(id).param(type).param(names.get(i)).param(qty).param(price).update();
            } else {
                int key=Integer.parseInt(lineId);
                if (!previous.remove(key)) throw new IllegalArgumentException("Khoản mục không thuộc hóa đơn này.");
                db.sql("UPDATE dbo.InvoiceDetails SET ItemType=?,ItemName=?,Quantity=?,UnitPrice=? WHERE InvDetailID=? AND InvoiceID=?")
                  .param(type).param(names.get(i)).param(qty).param(price).param(key).param(id).update();
            }
        }
        if (!previous.isEmpty()) db.sql("DELETE dbo.InvoiceDetails WHERE InvoiceID=:id AND InvDetailID IN (:lines)")
                                   .param("id",id).param("lines",previous).update();
        db.sql("UPDATE dbo.Invoices SET TotalAmount=?,PatientAmount=? WHERE InvoiceID=?")
          .param(total).param(due).param(id).update();
        return id;
    }

    @Transactional
    public void delete(int id) {
        if (!lock(id)) return;
        db.sql("DELETE dbo.InvoiceDetails WHERE InvoiceID=?").param(id).update();
        db.sql("DELETE dbo.Invoices WHERE InvoiceID=?").param(id).update();
    }
}
