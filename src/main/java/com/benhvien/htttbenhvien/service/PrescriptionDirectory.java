package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.PrescriptionRequest;
import com.benhvien.htttbenhvien.dto.response.PrescriptionRow;
import com.benhvien.htttbenhvien.repository.PrescriptionRepository;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PrescriptionDirectory {
    private final PrescriptionRepository repository;
    private final PrescriptionPayments payments;
    public PrescriptionDirectory(PrescriptionRepository repository,PrescriptionPayments payments){this.repository=repository;this.payments=payments;}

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
        var headers = repository.list(doctor, search);
        var lines = repository.previews(doctor, search).stream()
                .collect(Collectors.groupingBy(PrescriptionRow.Preview::PrescriptionID));
        var rows = headers.stream()
                .filter(row -> status.isBlank() || state((String)row.get("Status")).equals(state(status)))
                .map(row -> {
                    var id = (Integer)row.get("PrescriptionID");
                    var items = lines.getOrDefault(id, List.of());
                    String raw = (String)row.get("Status");
                    return new PrescriptionRow(id, (String)row.get("dateShort"), (String)row.get("DoctorName"),
                            (String)row.get("PatientName"), raw, state(raw), items.size(), items.stream().limit(3).toList());
                }).toList();
        return Map.of("rows", rows, "pending", rows.stream().filter(r -> "ChoCapPhat".equals(r.displayStatus())).count(),
                "dispensed", rows.stream().filter(r -> "DaCapPhat".equals(r.displayStatus())).count());
    }

    private Map<String,Object> header(HospitalPrincipal user,int id,boolean lock) {
        var rows=repository.header(id, RecordServiceDirectory.doctor(user), lock);
        if(rows.isEmpty()) throw DoctorVisitService.missing();
        var row=rows.getFirst();
        row.put("displayStatus",state((String)row.get("Status")));
        return row;
    }
    @Transactional(readOnly=true)
    public Map<String,Object> details(HospitalPrincipal user,int id) {
        var row=header(user,id,false);
        var lines=payments.receiptLines(id);
        if(lines.isEmpty()) lines=repository.lines(id);
        return Map.of("row",row,"lines",lines,"total",lines.stream().map(l->(BigDecimal)l.get("amount")).reduce(BigDecimal.ZERO,BigDecimal::add));
    }
    public Map<String,Object> options(HospitalPrincipal user,Integer id) {
        Integer doctor=RecordServiceDirectory.doctor(user);
        var records=repository.records(doctor, id);
        var doctors=repository.doctors(doctor);
        var meds=repository.medicines(id);
        return Map.of("RecordId",records,"DoctorId",doctors,"medicines",meds);
    }

    private boolean billed(int id,int record){
        return repository.billed(id, record)>0;
    }
    private Integer paidInvoice(int record) {
        if(!payments.enabled()) return null;
        var invoices=repository.paidInvoices(record, DoctorBilling.PAID);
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
    static List<Line> parse(PrescriptionRequest f) {
        var ids=f.medicineIds();
        var quantities=f.quantities();
        var dosages=f.dosages();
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
    public int save(HospitalPrincipal user,Integer id,PrescriptionRequest form){
        Map<String,Object> previous=id==null?Map.of():header(user,id,true);
        Integer linked=id==null?null:editable(previous,id);
        int record=Integer.parseInt(form.recordId()),doctor=Integer.parseInt(form.doctorId());
        Integer scope=RecordServiceDirectory.doctor(user);
        if(scope!=null && (scope!=doctor || (!Objects.equals(previous.get("RecordID"),record) &&
                repository.owns(record, scope)==0)))
            throw DoctorVisitService.missing();
        if(!Objects.equals(previous.get("DoctorID"),doctor) && repository.validDoctor(doctor)==0) throw new IllegalArgumentException("Vui lòng chọn bác sĩ kê đơn.");
        var lines=parse(form);
        for(var line:lines){
            int count=repository.medicineCount(line.medicine(), id);
            if(count==0) throw new IllegalArgumentException("Thuốc đã ngừng sử dụng hoặc không tồn tại.");
        }
        String status=form.status(),note=form.note();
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
        if(id==null) id=repository.insert(record, doctor, note, status);
        else{
            repository.update(record, doctor, note, status, id);
            repository.deleteLines(id);
        }
        for(var line:lines)repository.insertLine(id, line.medicine(), line.quantity(), line.dosage());
        if(creating && paid!=null) payments.open(id,paid);
        return id;
    }
    @Transactional
    public void delete(HospitalPrincipal user,int id) {
        Integer linked=editable(header(user,id,true),id);
        if(linked!=null) payments.cancel(id,linked);
        repository.deleteLines(id);
        repository.delete(id);
    }
}
