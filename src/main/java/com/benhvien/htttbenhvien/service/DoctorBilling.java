package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.ClinicalOrderRequest;
import com.benhvien.htttbenhvien.dto.request.ClinicalPrescription;
import com.benhvien.htttbenhvien.dto.request.MedicalRecordRequest;
import com.benhvien.htttbenhvien.repository.DoctorBillingRepository;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class DoctorBilling {
    public static final Set<String> PAID=Set.of("DaThanhToan","Đã thanh toán","Paid","Hoàn thành","Completed");
    public static final Set<String> UNPAID=Set.of("ChuaThanhToan","Chưa thanh toán","Pending","Mới","New","Unpaid");
    static final Set<String> PENDING_RX=Set.of("ChoCapPhat","Chờ cấp phát","Pending","Mới","New");
    private final DoctorBillingRepository repository;
    private final DoctorVisitService visits;
    private final PrescriptionPayments payments;
    public DoctorBilling(DoctorBillingRepository repository,DoctorVisitService visits,PrescriptionPayments payments) {
        this.repository=repository;this.visits=visits;this.payments=payments;
    }

    private Map<String,Object> invoice(int record) {
        var rows=repository.lockInvoice(record);
        return rows.isEmpty()?null:rows.getFirst();
    }
    private int billFor(int record,int patient,boolean serviceChange) {
        var bill=invoice(record);
        int id;
        if(bill==null) {
            id=repository.insertInvoice(record, patient);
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
        if(repository.consultationCount(id)==0) {
            repository.addConsultation(id);
            adjust(id,new BigDecimal("150000"));
        }
        return id;
    }

    void adjust(int invoice,BigDecimal difference) {
        repository.adjust(invoice, difference);
    }

    public void saveRecord(int doctor, int record, MedicalRecordRequest request) {
        var owner=visits.owned(doctor,record);
        boolean inpatient = "Nhập viện".equals(request.recordType());
        var p = VitalSigns.recordValues(request);
        p.put("TargetDeptId", request.targetDeptId());
        p.put("AdmissionNotes", request.admissionNotes());
        if(inpatient) {
            if(repository.departmentCount(p.get("TargetDeptId"))==0) throw new IllegalArgumentException("Vui lòng chọn khoa điều trị.");
        } else {p.put("TargetDeptId",null);p.put("AdmissionNotes",null);}
        repository.saveRecord(record, p);
        if(owner.get("AppointmentID")!=null) repository.completeAppointment(owner.get("AppointmentID"));
        var bill=invoice(record);
        if(bill!=null && PAID.contains(Objects.toString(bill.get("Status"),""))) return;
        int invoice=billFor(record,(int)owner.get("PatientID"),false);
        repository.finalizeInvoice(invoice, record);
    }

    private void removeLine(int invoice,String type,int item,int quantity) {
        var rows=repository.lockLine(invoice, type, item, quantity);
        if(rows.isEmpty()) throw new IllegalArgumentException("Chi tiết hóa đơn không khớp. Vui lòng đối chiếu với thu ngân.");
        repository.deleteLine(rows.getFirst().get("InvDetailID"));
        adjust(invoice,((BigDecimal)rows.getFirst().get("amount")).negate());
    }

    public void addServices(int doctor, int record, List<ClinicalOrderRequest> orders) {
        var owner = visits.owned(doctor, record);
        if (orders.isEmpty()) throw new IllegalArgumentException("Vui lòng chọn ít nhất một dịch vụ.");
        var notes = new LinkedHashMap<Integer,String>();
        for (var order : orders) {
            if (notes.containsKey(order.serviceId()))
                throw new IllegalArgumentException("Mỗi dịch vụ chỉ được chọn một lần.");
            notes.put(order.serviceId(), order.note());
        }
        if (!Collections.disjoint(notes.keySet(), visits.pendingServiceIds(record)))
            throw new IllegalArgumentException("Có dịch vụ đã được chỉ định và đang chờ thực hiện. Vui lòng kiểm tra lại.");
        var items = repository.services(notes.keySet());
        if (items.size() != notes.size()) throw new IllegalArgumentException("Có dịch vụ không còn trong danh mục.");

        int invoice = billFor(record, (int)owner.get("PatientID"), true);
        BigDecimal total = BigDecimal.ZERO;
        for (var item : items) {
            int id = (int)item.get("ServiceID");
            repository.addOrder(record, doctor, id, notes.get(id));
            total = total.add(addServiceLine(invoice, id, item));
        }
        adjust(invoice, total);
    }

    public void service(int doctor,int record,int rsId,Integer service,String note) {
        var owner=visits.owned(doctor,record);
        int invoice=billFor(record,(int)owner.get("PatientID"),true);
        var old=repository.lockOrder(rsId, record);
        if(old.isEmpty()) throw DoctorVisitService.missing();
        if(!Set.of("Chờ thực hiện","ChoThucHien").contains(Objects.toString(old.getFirst().get("Status"),""))) throw new IllegalArgumentException("Chỉ định đã hoặc đang được thực hiện.");
        int previous=(int)old.getFirst().get("ServiceID");
        if(Objects.equals(previous,service)) {
            repository.updateNote(rsId, note);
            return;
        }
        if (service != null && visits.pendingServiceIds(record).contains(service))
            throw new IllegalArgumentException("Dịch vụ này đã có chỉ định đang chờ thực hiện.");
        removeLine(invoice,"Dịch vụ",previous,1);
        if(service==null) {repository.deleteOrder(rsId);return;}
        var items=repository.service(service);
        if(items.isEmpty()) throw new IllegalArgumentException("Dịch vụ không tồn tại.");
        repository.changeService(rsId, service, note);
        adjust(invoice, addServiceLine(invoice, service, items.getFirst()));
    }

    private BigDecimal addServiceLine(int invoice, int service, Map<String,Object> item) {
        var price = (BigDecimal)item.get("BasePrice");
        repository.addServiceLine(invoice, service, (String)item.get("ServiceName"), price);
        return price;
    }

    public void seal(int doctor,int record,boolean close) {
        visits.owned(doctor,record);
        var bill=invoice(record);
        if(bill==null) throw new IllegalArgumentException("Chưa có hóa đơn.");
        String status=Objects.toString(bill.get("Status"),"");
        if(close && repository.orderCount(record)==0)
            throw new IllegalArgumentException("Chưa có chỉ định cận lâm sàng nào để chốt!");
        if(close ? !"ChuaChot".equals(status) : !UNPAID.contains(status)) throw new IllegalArgumentException("Hóa đơn không ở trạng thái cho phép chốt hoặc mở khóa.");
        repository.setStatus((int) bill.get("InvoiceID"), close ? "ChuaThanhToan" : "ChuaChot");
    }

    public void prescription(int doctor, int record, ClinicalPrescription prescription) {
        var owner=visits.owned(doctor,record);
        var bill=payments.enabled()?invoice(record):null;
        boolean supplement=bill!=null && PAID.contains(Objects.toString(bill.get("Status"),""));
        if(supplement && !owner.get("PatientID").equals(bill.get("PatientID"))) throw PrescriptionPayments.mismatch();
        int invoice=supplement?(int)bill.get("InvoiceID"):billFor(record,(int)owner.get("PatientID"),false);
        updatePrescription(doctor, record, invoice, prescription, false, supplement);
    }

    void updatePrescription(int doctor, int record, int invoice, ClinicalPrescription request,
                            boolean emergency, boolean supplement) {
        Integer rx = request.id();
        var medicines = request.medicines();
        var quantities = request.quantities();
        var dosages = request.dosages();
        boolean delete = request.delete();
        if(delete && rx==null) throw DoctorVisitService.missing();
        if(!delete && (medicines.isEmpty() || medicines.size()!=quantities.size() || medicines.size()!=dosages.size() || new HashSet<>(medicines).size()!=medicines.size()))
            throw new IllegalArgumentException("Vui lòng kiểm tra các dòng thuốc, số lượng và liều dùng.");
        if(rx!=null) {
            var rows=repository.lockPrescription(rx, record, emergency, doctor);
            if(rows.isEmpty()) throw DoctorVisitService.missing();
            if(!PENDING_RX.contains(Objects.toString(rows.getFirst().get("Status"),""))) throw new IllegalArgumentException("Đơn thuốc không còn chờ cấp phát.");
            if(payments.pending(rx,invoice)!=supplement) throw PrescriptionPayments.mismatch();
            if(supplement && delete) payments.cancel(rx,invoice);
            if(!supplement) {
                var old=repository.prescriptionLines(rx);
                for(var line:old) removeLine(invoice,"Thuốc",(int)line.get("MedicineID"),(int)line.get("Quantity"));
            }
            repository.deleteLines(rx);
            if(delete) { repository.deletePrescription(rx); return; }
        } else {
            rx=repository.insertPrescription(record, doctor, emergency ? "Kê thuốc cấp cứu khẩn" : "");
            if(supplement) payments.open(rx,invoice);
        }
        for(int n=0;n<medicines.size();n++) {
            int medicine=medicines.get(n),qty=quantities.get(n);
            if(qty<1 || dosages.get(n).isBlank()) throw new IllegalArgumentException("Vui lòng nhập số lượng và liều dùng cho từng thuốc.");
            var items=repository.medicine(medicine);
            if(items.isEmpty()) throw new IllegalArgumentException("Thuốc không còn trong danh mục.");
            var item=items.getFirst();
            repository.addMedicine(rx, medicine, qty, dosages.get(n));
            if(supplement) continue;
            repository.addMedicineLine(invoice, medicine, (String) item.get("MedicineName"), qty, (BigDecimal) item.get("Price"));
            adjust(invoice,((BigDecimal)item.get("Price")).multiply(BigDecimal.valueOf(qty)));
        }
    }

    public Map<String,Object> payment(int doctor,int id,boolean confirm) {
        var rows=repository.lockPayment(id, doctor);
        if(rows.isEmpty()) throw DoctorVisitService.missing();
        var row=rows.getFirst();
        boolean paid=PAID.contains(Objects.toString(row.get("Status"),""));
        if(!confirm) return Map.of("isPaid",paid,"method",Objects.toString(row.get("PaymentMethod"),""));
        if(!paid && !UNPAID.contains(Objects.toString(row.get("Status"),""))) return Map.of("success",false,"message","Hóa đơn chưa chốt.");
        if(!paid) repository.confirmTransfer(id);
        return Map.of("success",true,"message",paid?"Hóa đơn đã được thanh toán từ trước.":"Xác nhận thanh toán chuyển khoản thành công!");
    }
}
