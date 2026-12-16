package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MultiValueMap;

@Service
public class PrescriptionDirectory {
    private final JdbcClient db;
    private final PrescriptionPayments payments;
    public PrescriptionDirectory(JdbcClient db,PrescriptionPayments payments){this.db=db;this.payments=payments;}

    private static final String HEADER="""
        SELECT rx.PrescriptionID,rx.RecordID,rx.DoctorID,rx.Status,rx.Note,CONVERT(char(10),rx.CreateDate,103) dateShort,
               FORMAT(rx.CreateDate,'dd/MM/yyyy HH:mm') dateFull,e.FullName DoctorName,p.FullName PatientName
        FROM dbo.Prescriptions rx %s JOIN dbo.MedicalRecords r ON rx.RecordID=r.RecordID
        JOIN dbo.Patients p ON r.PatientID=p.PatientID LEFT JOIN dbo.Employees e ON rx.DoctorID=e.EmpID
        """;
    private static final String LINES="""
        SELECT l.PrescriptionID,l.MedicineID,l.Quantity,l.Dosage,m.MedicineName,m.MedicineCode,m.Unit,m.Price,
               COALESCE(m.Price*l.Quantity,0) amount FROM dbo.PrescriptionDetails l JOIN dbo.Medicines m ON m.MedicineID=l.MedicineID
        """;
    private static final String SCOPE=" (:doctor IS NULL OR rx.DoctorID=:doctor) ";
    static String state(String raw){
        return switch(Objects.toString(raw,"")){
            case "Chờ cấp phát","Pending","Mới","New" -> "ChoCapPhat";
            case "Đã cấp phát","Dispensed","Completed","Hoàn thành" -> "DaCapPhat";
            case "Đã hủy","Cancelled" -> "Huy";
            default -> Objects.toString(raw,"");
        };
    }

    @Transactional(readOnly=true)
    public Map<String,Object> page(HospitalPrincipal user,String search,String status) {
        Integer doctor=RecordServiceDirectory.doctor(user);
        String where=" WHERE "+SCOPE+" AND (:q='' OR CHARINDEX(:q,p.FullName)>0 OR CHARINDEX(:q,e.FullName)>0)";
        var rows=db.sql(HEADER.formatted("")+where+" ORDER BY rx.CreateDate DESC,rx.PrescriptionID DESC")
                .param("doctor",doctor).param("q",search).query().listOfRows().stream()
                .filter(row->status.isBlank() || state((String)row.get("Status")).equals(state(status))).toList();
        var lines=db.sql(LINES+"""
                JOIN dbo.Prescriptions rx ON rx.PrescriptionID=l.PrescriptionID JOIN dbo.MedicalRecords r ON rx.RecordID=r.RecordID
                JOIN dbo.Patients p ON r.PatientID=p.PatientID LEFT JOIN dbo.Employees e ON rx.DoctorID=e.EmpID
                """+where+" ORDER BY l.PrescriptionID,l.MedicineID").param("doctor",doctor).param("q",search).query().listOfRows()
                .stream().collect(Collectors.groupingBy(l->l.get("PrescriptionID")));
        for(var row:rows) {
            row.put("displayStatus",state((String)row.get("Status")));
            var items=lines.getOrDefault(row.get("PrescriptionID"),List.of());
            row.put("lineCount",items.size());
            row.put("preview",items.stream().limit(3).toList());
        }
        return Map.of("rows",rows,"pending",rows.stream().filter(r->"ChoCapPhat".equals(r.get("displayStatus"))).count(),
                "dispensed",rows.stream().filter(r->"DaCapPhat".equals(r.get("displayStatus"))).count());
    }

    private Map<String,Object> header(HospitalPrincipal user,int id,boolean lock) {
        var rows=db.sql(HEADER.formatted(lock?"WITH(UPDLOCK,HOLDLOCK)":"")+" WHERE rx.PrescriptionID=:id AND "+SCOPE)
                .param("id",id).param("doctor",RecordServiceDirectory.doctor(user)).query().listOfRows();
        if(rows.isEmpty()) throw DoctorVisitService.missing();
        var row=rows.getFirst();
        row.put("displayStatus",state((String)row.get("Status")));
        return row;
    }
    @Transactional(readOnly=true)
    public Map<String,Object> details(HospitalPrincipal user,int id) {
        var row=header(user,id,false);
        var lines=payments.receiptLines(id);
        if(lines.isEmpty()) lines=db.sql(LINES+" WHERE l.PrescriptionID=? ORDER BY l.MedicineID").param(id).query().listOfRows();
        return Map.of("row",row,"lines",lines,"total",lines.stream().map(l->(BigDecimal)l.get("amount")).reduce(BigDecimal.ZERO,BigDecimal::add));
    }
    public Map<String,Object> options(HospitalPrincipal user,Integer id) {
        Integer doctor=RecordServiceDirectory.doctor(user);
        var records=db.sql("""
            SELECT r.RecordID id,CONCAT('BA #',r.RecordID,' - ',p.FullName) label FROM dbo.MedicalRecords r
            JOIN dbo.Patients p ON p.PatientID=r.PatientID WHERE :doc IS NULL OR r.DoctorID=:doc OR EXISTS(
            SELECT 1 FROM dbo.Prescriptions rx WHERE rx.PrescriptionID=:id AND rx.RecordID=r.RecordID AND rx.DoctorID=:doc)
            ORDER BY r.RecordID DESC
            """).param("doc",doctor).param("id",id).query().listOfRows();
        var doctors=db.sql("SELECT EmpID id,FullName label FROM dbo.Employees WHERE JobTitle=N'Bác sĩ' AND (:doc IS NULL OR EmpID=:doc) ORDER BY FullName")
                .param("doc",doctor).query().listOfRows();
        var meds=db.sql("""
            SELECT m.MedicineID,m.MedicineName,m.Price,m.StockQuantity,m.Unit FROM dbo.Medicines m
            WHERE COALESCE(m.IsActive,1)=1 OR EXISTS(SELECT 1 FROM dbo.PrescriptionDetails l WHERE l.MedicineID=m.MedicineID AND l.PrescriptionID=?)
            ORDER BY m.MedicineName,m.MedicineID
            """).param(id).query().listOfRows();
        return Map.of("RecordId",records,"DoctorId",doctors,"medicines",meds);
    }

    private boolean billed(int id,int record){
        return db.sql("""
            SELECT COUNT(*) FROM dbo.InvoiceDetails i WITH(UPDLOCK,HOLDLOCK) JOIN dbo.Invoices b ON b.InvoiceID=i.InvoiceID
            JOIN dbo.PrescriptionDetails l ON l.MedicineID=i.ItemID
            WHERE l.PrescriptionID=? AND b.RecordID=? AND i.ItemType=N'Thuốc' AND COALESCE(b.Status,'')<>'Huy'
            """).param(id).param(record).query(Integer.class).single()>0;
    }
    private Integer paidInvoice(int record) {
        if(!payments.enabled()) return null;
        var invoices=db.sql("""
                SELECT i.InvoiceID,i.PatientID,r.PatientID ownerId FROM dbo.Invoices i WITH(UPDLOCK,HOLDLOCK)
                JOIN dbo.MedicalRecords r ON r.RecordID=i.RecordID
                WHERE i.RecordID=:record AND i.Status IN (:paid)
                """).param("record",record).param("paid",DoctorBilling.PAID).query().listOfRows();
        if(invoices.isEmpty()) return null;
        var invoice=invoices.getFirst();
        if(!Objects.equals(invoice.get("ownerId"),invoice.get("PatientID"))) throw PrescriptionPayments.mismatch();
        return (Integer)invoice.get("InvoiceID");
    }

    private Integer editable(Map<String,Object> row,int id) {
        if("DaCapPhat".equals(row.get("displayStatus"))) throw new IllegalArgumentException("Đơn thuốc đã cấp phát.");
        int record=(int)row.get("RecordID");
        Integer invoice=paidInvoice(record);
        if(payments.pending(id,invoice==null?-1:invoice)) return invoice;
        if(billed(id,record)) throw new IllegalArgumentException("Đơn thuốc đã có trên hóa đơn. Hãy điều chỉnh từ màn hình khám hoặc quầy cấp phát.");
        return null;
    }

    public record Line(int medicine,int quantity,String dosage){}
    static List<Line> parse(MultiValueMap<String,String> f) {
        var ids=f.getOrDefault("MedicineIds",List.of());
        var quantities=f.getOrDefault("Quantities",List.of());
        var dosages=f.getOrDefault("Dosages",List.of());
        Set<Integer> seen=new HashSet<>();
        var result=new ArrayList<Line>();
        for(int i=0;i<ids.size();i++){
            if(ids.get(i).isBlank()) continue;
            int medicine=Integer.parseInt(ids.get(i)),qty=i<quantities.size()?Integer.parseInt(quantities.get(i)):1;
            if(medicine<=0 || qty<=0 || !seen.add(medicine)) throw new IllegalArgumentException("Vui lòng kiểm tra thuốc trùng và số lượng trong đơn.");
            result.add(new Line(medicine,qty,i<dosages.size()?dosages.get(i):""));
        }
        return result;
    }
    @Transactional
    public int save(HospitalPrincipal user,Integer id,MultiValueMap<String,String> form){
        Map<String,Object> previous=id==null?Map.of():header(user,id,true);
        Integer linked=id==null?null:editable(previous,id);
        int record=Integer.parseInt(form.getFirst("RecordId")),doctor=Integer.parseInt(form.getFirst("DoctorId"));
        Integer scope=RecordServiceDirectory.doctor(user);
        if(scope!=null && (scope!=doctor || (!Objects.equals(previous.get("RecordID"),record) &&
                db.sql("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE RecordID=? AND DoctorID=?").param(record).param(scope).query(Integer.class).single()==0)))
            throw DoctorVisitService.missing();
        if(!Objects.equals(previous.get("DoctorID"),doctor) && db.sql("SELECT COUNT(*) FROM dbo.Employees WHERE EmpID=? AND JobTitle=N'Bác sĩ'")
                .param(doctor).query(Integer.class).single()==0) throw new IllegalArgumentException("Vui lòng chọn bác sĩ kê đơn.");
        var lines=parse(form);
        for(var line:lines){
            int count=db.sql("""
                SELECT COUNT(*) FROM dbo.Medicines m WHERE m.MedicineID=:medicine AND (COALESCE(m.IsActive,1)=1 OR EXISTS(
                SELECT 1 FROM dbo.PrescriptionDetails l WHERE l.PrescriptionID=:id AND l.MedicineID=m.MedicineID))
                """).param("medicine",line.medicine()).param("id",id).query(Integer.class).single();
            if(count==0) throw new IllegalArgumentException("Thuốc đã ngừng sử dụng hoặc không tồn tại.");
        }
        String status=form.getFirst("Status"),note=form.getFirst("Note");
        if(status==null || status.isBlank())status="ChoCapPhat";
        boolean creating=id==null;
        Integer paid=creating?paidInvoice(record):linked;
        if(!creating && linked==null && !Objects.equals(previous.get("RecordID"),record) && paidInvoice(record)!=null)
            throw new IllegalArgumentException("Hồ sơ đã thanh toán. Vui lòng tạo đơn phát sinh mới.");
        if(paid!=null) {
            if(!creating && (!Objects.equals(previous.get("RecordID"),record) || !Objects.equals(previous.get("DoctorID"),doctor)))
                throw new IllegalArgumentException("Không thể đổi hồ sơ hoặc bác sĩ khi đơn đã liên kết với phiếu thu.");
            if(!DoctorBilling.PENDING_RX.contains(status) || lines.isEmpty())
                throw new IllegalArgumentException("Đơn phát sinh cần có thuốc và chờ nhà thuốc thu tiền, cấp phát.");
        }
        if(id==null) id=db.sql("INSERT dbo.Prescriptions(RecordID,DoctorID,Note,Status,CreateDate) OUTPUT inserted.PrescriptionID VALUES(?,?,?,?,GETDATE())")
                .param(record).param(doctor).param(note).param(status).query(Integer.class).single();
        else{
            db.sql("UPDATE dbo.Prescriptions SET RecordID=?,DoctorID=?,Note=?,Status=? WHERE PrescriptionID=?")
                    .param(record).param(doctor).param(note).param(status).param(id).update();
            db.sql("DELETE dbo.PrescriptionDetails WHERE PrescriptionID=?").param(id).update();
        }
        for(var line:lines)db.sql("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity,Dosage) VALUES(?,?,?,?)")
                .param(id).param(line.medicine()).param(line.quantity()).param(line.dosage()).update();
        if(creating && paid!=null) payments.open(id,paid);
        return id;
    }
    @Transactional
    public void delete(HospitalPrincipal user,int id) {
        Integer linked=editable(header(user,id,true),id);
        if(linked!=null) payments.cancel(id,linked);
        db.sql("DELETE dbo.PrescriptionDetails WHERE PrescriptionID=?").param(id).update();
        db.sql("DELETE dbo.Prescriptions WHERE PrescriptionID=?").param(id).update();
    }
}
