package com.benhvien.htttbenhvien.service;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class DoctorBilling {
    public static final Set<String> PAID=Set.of("DaThanhToan","Đã thanh toán","Paid","Hoàn thành","Completed");
    public static final Set<String> UNPAID=Set.of("ChuaThanhToan","Chưa thanh toán","Pending","Mới","New","Unpaid");
    static final Set<String> PENDING_RX=Set.of("ChoCapPhat","Chờ cấp phát","Pending","Mới","New");
    private final JdbcClient db;
    private final DoctorVisitService visits;
    private final PrescriptionPayments payments;
    public DoctorBilling(JdbcClient db,DoctorVisitService visits,PrescriptionPayments payments) {
        this.db=db;this.visits=visits;this.payments=payments;
    }

    private Map<String,Object> invoice(int record) {
        var rows=db.sql("SELECT InvoiceID,Status,PatientID FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE RecordID=?").param(record).query().listOfRows();
        return rows.isEmpty()?null:rows.getFirst();
    }
    private int billFor(int record,int patient,boolean serviceChange) {
        var bill=invoice(record);
        int id;
        if(bill==null) {
            id=db.sql("""
                    INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,BhytAmount,DiscountAmount,PatientAmount,Status,PaymentMethod,Notes)
                    OUTPUT inserted.InvoiceID VALUES(?,?,0,0,0,0,'ChuaChot',N'Tiền mặt',N'Hóa đơn tự động sinh từ Bàn khám')
                    """).param(patient).param(record).query(Integer.class).single();
        } else {
            if (!Objects.equals(bill.get("PatientID"),patient))
                throw new IllegalArgumentException("Hóa đơn không thuộc bệnh nhân của bệnh án này.");
            String status=Objects.toString(bill.get("Status"),"");
            if (serviceChange && PAID.contains(status)) {
                throw new IllegalArgumentException("Hóa đơn đã thanh toán. Vui lòng liên hệ quầy Thu ngân để làm thủ tục hoàn trả nếu cần.");
            }
            if(PAID.contains(status) || status.equals("Huy")) throw new IllegalArgumentException("Hóa đơn đã thanh toán hoặc đã hủy. Vui lòng đối chiếu phần phát sinh với thu ngân.");
            if(serviceChange && !status.equals("ChuaChot")) throw new IllegalArgumentException("Vui lòng mở khóa chỉ định trước khi thay đổi.");
            id=(int)bill.get("InvoiceID");
        }
        if(db.sql("SELECT COUNT(*) FROM dbo.InvoiceDetails WHERE InvoiceID=? AND ItemType=N'Tiền khám'").param(id).query(Integer.class).single()==0) {
            db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Tiền khám',0,N'Tiền khám lâm sàng',1,150000)").param(id).update();
            adjust(id,new BigDecimal("150000"));
        }
        return id;
    }

    void adjust(int invoice,BigDecimal difference) {
        db.sql("""
                UPDATE dbo.Invoices SET TotalAmount=CASE WHEN COALESCE(TotalAmount,0)+:diff<0 THEN 0 ELSE COALESCE(TotalAmount,0)+:diff END,
                PatientAmount=CASE WHEN COALESCE(TotalAmount,0)+:diff-COALESCE(BhytAmount,0)-COALESCE(DiscountAmount,0)>0
                THEN COALESCE(TotalAmount,0)+:diff-COALESCE(BhytAmount,0)-COALESCE(DiscountAmount,0) ELSE 0 END WHERE InvoiceID=:id
                """).param("diff",difference).param("id",invoice).update();
    }

    public void saveRecord(int doctor,int record,Map<String,String> values) {
        var owner=visits.owned(doctor,record);
        String type=values.get("RecordType");
        boolean inpatient="Nhập viện".equals(type);
        Map<String,Object> p=VitalSigns.fromForm(values);
        for(String key:List.of("Symptoms","Diagnosis","Conclusion","IcdCode","Notes","RecordType","TargetDeptId","AdmissionNotes")) {
            String value=values.get(key); p.put(key,value==null||value.isBlank()?null:value.strip());
        }
        if(inpatient) {
            if(db.sql("SELECT COUNT(*) FROM dbo.Departments WHERE DeptID=TRY_CONVERT(int,?) AND DeptTypeID=1 AND DeptID<>1")
                    .param(p.get("TargetDeptId")).query(Integer.class).single()==0) throw new IllegalArgumentException("Vui lòng chọn khoa điều trị.");
        } else {p.put("TargetDeptId",null);p.put("AdmissionNotes",null);}
        db.sql("""
                UPDATE dbo.MedicalRecords SET Symptoms=:Symptoms,Diagnosis=:Diagnosis,Conclusion=:Conclusion,ICD_Code=:IcdCode,Notes=:Notes,BloodPressure=:BloodPressure,
                PulseRate=:PulseRate,Temperature=:Temperature,Height=:Height,Weight=:Weight,SpO2=:SpO2,RecordType=:RecordType,TargetDeptId=:TargetDeptId,AdmissionNotes=:AdmissionNotes WHERE RecordID=:id
                """).params(p).param("id",record).update();
        if(owner.get("AppointmentID")!=null) db.sql("UPDATE dbo.Appointments SET Status='CheckedIn' WHERE AppID=?").param(owner.get("AppointmentID")).update();
        var bill=invoice(record);
        if(bill!=null && PAID.contains(Objects.toString(bill.get("Status"),""))) return;
        int invoice=billFor(record,(int)owner.get("PatientID"),false);
        db.sql("UPDATE dbo.Invoices SET Status='ChuaThanhToan' WHERE InvoiceID=? AND Status='ChuaChot' AND NOT EXISTS(SELECT 1 FROM dbo.RecordServices WHERE RecordID=?)").param(invoice).param(record).update();
    }

    private void removeLine(int invoice,String type,int item,int quantity) {
        var rows=db.sql("""
                SELECT TOP(1) InvDetailID,Quantity*UnitPrice amount FROM dbo.InvoiceDetails WITH(UPDLOCK,HOLDLOCK)
                WHERE InvoiceID=? AND ItemType=? AND ItemID=? AND Quantity=? ORDER BY InvDetailID
                """).param(invoice).param(type).param(item).param(quantity).query().listOfRows();
        if(rows.isEmpty()) throw new IllegalArgumentException("Chi tiết hóa đơn không khớp. Vui lòng đối chiếu với thu ngân.");
        db.sql("DELETE dbo.InvoiceDetails WHERE InvDetailID=?").param(rows.getFirst().get("InvDetailID")).update();
        adjust(invoice,((BigDecimal)rows.getFirst().get("amount")).negate());
    }

    public void service(int doctor,int record,Integer rsId,Integer service,String note) {
        var owner=visits.owned(doctor,record);
        int invoice=billFor(record,(int)owner.get("PatientID"),true);
        if(rsId!=null) {
            var old=db.sql("SELECT ServiceID,Status FROM dbo.RecordServices WITH(UPDLOCK,HOLDLOCK) WHERE RS_ID=? AND RecordID=?")
                    .param(rsId).param(record).query().listOfRows();
            if(old.isEmpty()) throw DoctorVisitService.missing();
            if(!Set.of("Chờ thực hiện","ChoThucHien").contains(Objects.toString(old.getFirst().get("Status"),""))) throw new IllegalArgumentException("Chỉ định đã hoặc đang được thực hiện.");
            int previous=(int)old.getFirst().get("ServiceID");
            if(Objects.equals(previous,service)) {
                db.sql("UPDATE dbo.RecordServices SET ResultValue=:note WHERE RS_ID=:id").param("note",note).param("id",rsId).update();
                return;
            }
            removeLine(invoice,"Dịch vụ",previous,1);
            if(service==null) {db.sql("DELETE dbo.RecordServices WHERE RS_ID=?").param(rsId).update();return;}
        }
        var items=db.sql("SELECT ServiceName,BasePrice FROM dbo.MedicalServices WHERE ServiceID=?").param(service).query().listOfRows();
        if(items.isEmpty()) throw new IllegalArgumentException("Dịch vụ không tồn tại.");
        if(rsId==null) db.sql("INSERT dbo.RecordServices(RecordID,DoctorID,ServiceID,ExecuteDate,Status,ResultValue) VALUES(:record,:doctor,:service,GETDATE(),N'Chờ thực hiện',:note)")
                .param("record",record).param("doctor",doctor).param("service",service).param("note",note).update();
        else db.sql("UPDATE dbo.RecordServices SET ServiceID=:service,ResultValue=:note WHERE RS_ID=:rs").param("service",service).param("note",note).param("rs",rsId).update();
        var item=items.getFirst();
        db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Dịch vụ',?,?,1,?)")
                .param(invoice).param(service).param(item.get("ServiceName")).param(item.get("BasePrice")).update();
        adjust(invoice,(BigDecimal)item.get("BasePrice"));
    }

    public void seal(int doctor,int record,boolean close) {
        visits.owned(doctor,record);
        var bill=invoice(record);
        if(bill==null) throw new IllegalArgumentException("Chưa có hóa đơn.");
        String status=Objects.toString(bill.get("Status"),"");
        if(close && db.sql("SELECT COUNT(*) FROM dbo.RecordServices WHERE RecordID=?").param(record).query(Integer.class).single()==0)
            throw new IllegalArgumentException("Chưa có chỉ định cận lâm sàng nào để chốt!");
        if(close ? !"ChuaChot".equals(status) : !UNPAID.contains(status)) throw new IllegalArgumentException("Hóa đơn không ở trạng thái cho phép chốt hoặc mở khóa.");
        db.sql("UPDATE dbo.Invoices SET Status=? WHERE InvoiceID=?").param(close?"ChuaThanhToan":"ChuaChot").param(bill.get("InvoiceID")).update();
    }

    public void prescription(int doctor,int record,Integer rx,List<Integer> medicines,List<Integer> quantities,List<String> dosages,boolean delete) {
        var owner=visits.owned(doctor,record);
        var bill=payments.enabled()?invoice(record):null;
        boolean supplement=bill!=null && PAID.contains(Objects.toString(bill.get("Status"),""));
        if(supplement && !owner.get("PatientID").equals(bill.get("PatientID"))) throw PrescriptionPayments.mismatch();
        int invoice=supplement?(int)bill.get("InvoiceID"):billFor(record,(int)owner.get("PatientID"),false);
        updatePrescription(doctor,record,invoice,rx,medicines,quantities,dosages,delete,false,supplement);
    }

    void updatePrescription(int doctor,int record,int invoice,Integer rx,List<Integer> medicines,List<Integer> quantities,
                            List<String> dosages,boolean delete,boolean emergency,boolean supplement) {
        if(delete && rx==null) throw DoctorVisitService.missing();
        if(!delete && (medicines.isEmpty() || medicines.size()!=quantities.size() || medicines.size()!=dosages.size() || new HashSet<>(medicines).size()!=medicines.size()))
            throw new IllegalArgumentException("Vui lòng kiểm tra các dòng thuốc, số lượng và liều dùng.");
        if(rx!=null) {
            var rows=db.sql("SELECT Status FROM dbo.Prescriptions WITH(UPDLOCK,HOLDLOCK) WHERE PrescriptionID=? AND RecordID=? AND (?=1 OR DoctorID=?)").param(rx).param(record).param(emergency?1:0).param(doctor).query().listOfRows();
            if(rows.isEmpty()) throw DoctorVisitService.missing();
            if(!PENDING_RX.contains(Objects.toString(rows.getFirst().get("Status"),""))) throw new IllegalArgumentException("Đơn thuốc không còn chờ cấp phát.");
            if(payments.pending(rx,invoice)!=supplement) throw PrescriptionPayments.mismatch();
            if(supplement && delete) payments.cancel(rx,invoice);
            if(!supplement) {
                var old=db.sql("SELECT MedicineID,Quantity FROM dbo.PrescriptionDetails WHERE PrescriptionID=?").param(rx).query().listOfRows();
                for(var line:old) removeLine(invoice,"Thuốc",(int)line.get("MedicineID"),(int)line.get("Quantity"));
            }
            db.sql("DELETE dbo.PrescriptionDetails WHERE PrescriptionID=?").param(rx).update();
            if(delete) { db.sql("DELETE dbo.Prescriptions WHERE PrescriptionID=?").param(rx).update(); return; }
        } else {
            rx=db.sql("INSERT dbo.Prescriptions(RecordID,DoctorID,CreateDate,Status,Note) OUTPUT inserted.PrescriptionID VALUES(?,?,GETDATE(),'ChoCapPhat',?)")
                    .param(record).param(doctor).param(emergency?"Kê thuốc cấp cứu khẩn":"").query(Integer.class).single();
            if(supplement) payments.open(rx,invoice);
        }
        for(int n=0;n<medicines.size();n++) {
            int medicine=medicines.get(n),qty=quantities.get(n);
            if(qty<1 || dosages.get(n).isBlank()) throw new IllegalArgumentException("Vui lòng nhập số lượng và liều dùng cho từng thuốc.");
            var items=db.sql("SELECT MedicineName,Price FROM dbo.Medicines WHERE MedicineID=? AND COALESCE(IsActive,1)=1").param(medicine).query().listOfRows();
            if(items.isEmpty()) throw new IllegalArgumentException("Thuốc không còn trong danh mục.");
            var item=items.getFirst();
            db.sql("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity,Dosage) VALUES(?,?,?,?)").param(rx).param(medicine).param(qty).param(dosages.get(n)).update();
            if(supplement) continue;
            db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Thuốc',?,?,?,?)")
                    .param(invoice).param(medicine).param(item.get("MedicineName")).param(qty).param(item.get("Price")).update();
            adjust(invoice,((BigDecimal)item.get("Price")).multiply(BigDecimal.valueOf(qty)));
        }
    }

    public Map<String,Object> payment(int doctor,int id,boolean confirm) {
        var rows=db.sql("""
                SELECT i.Status,i.PaymentMethod,i.PatientAmount,i.TotalAmount,i.BhytAmount,i.DiscountAmount FROM dbo.Invoices i WITH(UPDLOCK,HOLDLOCK)
                JOIN dbo.MedicalRecords r ON i.RecordID=r.RecordID WHERE i.InvoiceID=? AND r.DoctorID=?
                """).param(id).param(doctor).query().listOfRows();
        if(rows.isEmpty()) throw DoctorVisitService.missing();
        var row=rows.getFirst();
        boolean paid=PAID.contains(Objects.toString(row.get("Status"),""));
        if(!confirm) return Map.of("isPaid",paid,"method",Objects.toString(row.get("PaymentMethod"),""));
        if(!paid && !UNPAID.contains(Objects.toString(row.get("Status"),""))) return Map.of("success",false,"message","Hóa đơn chưa chốt.");
        if(!paid) db.sql("""
                UPDATE dbo.Invoices SET Status='DaThanhToan',PaymentDate=GETDATE(),PaymentMethod=N'Chuyển khoản',Notes=N'Bác sĩ xác nhận chuyển khoản ngân hàng tại phòng khám.',
                PatientAmount=CASE WHEN COALESCE(PatientAmount,0)<>0 THEN PatientAmount WHEN COALESCE(TotalAmount,0)-COALESCE(BhytAmount,0)-COALESCE(DiscountAmount,0)>0
                THEN COALESCE(TotalAmount,0)-COALESCE(BhytAmount,0)-COALESCE(DiscountAmount,0) ELSE 0 END WHERE InvoiceID=?
                """).param(id).update();
        return Map.of("success",true,"message",paid?"Hóa đơn đã được thanh toán từ trước.":"Xác nhận thanh toán chuyển khoản thành công!");
    }
}
