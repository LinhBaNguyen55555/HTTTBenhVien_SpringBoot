package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.ClinicalPrescription;
import com.benhvien.htttbenhvien.dto.request.EmergencyIdentity;
import com.benhvien.htttbenhvien.dto.request.EmergencyRequest;
import com.benhvien.htttbenhvien.dto.response.VitalObservation;
import com.benhvien.htttbenhvien.repository.EmergencyVisitRepository;
import com.benhvien.htttbenhvien.validation.InputRules;
import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmergencyVisitService {
    private final EmergencyVisitRepository repository;
    private final DoctorVisitService visits;
    private final DoctorBilling billing;
    private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    public EmergencyVisitService(EmergencyVisitRepository repository,DoctorVisitService visits,DoctorBilling billing) {
        this.repository=repository;this.visits=visits;this.billing=billing;
    }

    public Map<String,Object> dashboard() {
        var rows=repository.active(DoctorBilling.PAID);
        var model=new HashMap<String,Object>();
        model.put("activeCount",rows.size());
        double seconds=rows.stream().map(row->(Number)row.get("seconds")).filter(Objects::nonNull).mapToDouble(Number::doubleValue).average().orElse(0);
        model.put("avgWait",BigDecimal.valueOf(seconds/60).setScale(1,RoundingMode.HALF_EVEN));
        for(int level=1;level<=5;level++){
            final int current=level;
            model.put("triage"+level,rows.stream().filter(r->Objects.equals(r.get("TriageLevel"),current)).toList());
        }
        var counts=repository.counts();
        model.putAll(counts);
        var doctors=repository.emergencyDoctors();
        if(doctors.isEmpty()) doctors=repository.fallbackDoctors();
        model.put("doctors",doctors);
        model.put("departments",repository.departments());
        return model;
    }

    private enum Access { READ, CLINICAL, BILLING }

    private Map<String,Object> record(int id,Access access) {
        var row=repository.record(id, access != Access.READ).stream().findFirst().orElseThrow(DoctorVisitService::missing);
        boolean paidActive=access==Access.CLINICAL && "Cấp cứu".equals(row.get("RecordType"))
                && DoctorBilling.PAID.contains(Objects.toString(row.get("Status"),""));
        if(access!=Access.READ && !paidActive && !CashierBilling.EMERGENCY.equals(row.get("Status")))
            throw new IllegalArgumentException("Hồ sơ cấp cứu đã chốt hoặc hóa đơn không còn ở trạng thái ghi nợ.");
        return row;
    }

    @Transactional(readOnly=true)
    public Map<String,Object> examine(int id) {
        record(id,Access.READ);
        var model=visits.view(0,id,true,true);
        model.put("demographics",repository.demographics(id));
        model.put("debtItems",repository.debtItems(id));
        model.put("departments",repository.departments());
        return model;
    }

    private static int level(int value) {
        if(value<1 || value>5) throw new IllegalArgumentException("Vui lòng chọn mức phân loại từ 1 đến 5.");
        return value;
    }
    private static String observation(Map<String,Object> vitals) {
        var fields=new StringJoiner("|");
        for(String k:List.of("BloodPressure","PulseRate","Temperature","SpO2")) fields.add(Objects.toString(vitals.get(k),""));
        return fields.add(LocalDateTime.now().format(STAMP)).toString();
    }

    public Map<String,Object> lookup(String phone) {
        if (phone.isBlank()) return Map.of("success",false);
        var rows=repository.byPhone(phone);
        if (rows.size()>1) return Map.of("success",false,"ambiguous",true);
        if (rows.size()==1) {
            var row=rows.getFirst();
            return Map.of(
                "success",true,
                "patientId",row.get("PatientID"),
                "fullName",Objects.toString(row.get("FullName"),""),
                "patientCode",Objects.toString(row.get("PatientCode"),""),
                "age",row.get("age"),
                "gender",Boolean.TRUE.equals(row.get("Gender")),
                "address",Objects.toString(row.get("Address"),"")
            );
        }
        return Map.of("success",false);
    }

    private int existingPatient(Map<String,Object> row, EmergencyRequest.Triage form, boolean matched) {
        int id = (int) row.get("PatientID");
        String age = form.age(), gender = form.matchedGender();
        // Tuổi ước lượng không thay thế ngày sinh đã xác minh.
        if (!row.get("FullName").toString().strip().equalsIgnoreCase(form.fullName())
                || (age != null && !age.equals(row.get("age").toString()))
                || (gender != null && !gender.equals(row.get("Gender").toString()))) {
            throw new IllegalArgumentException("Thông tin không khớp hồ sơ. Hãy tìm lại theo số điện thoại và xác minh danh tính.");
        }
        String address = form.address();
        String previous = Objects.toString(row.get("Address"),"").strip();
        if (address != null && !address.equals(previous)) {
            if (!matched || !previous.equals(form.originalAddress()))
                throw new IllegalArgumentException("Vui lòng tìm lại hồ sơ và kiểm tra địa chỉ trước khi cập nhật.");
            repository.changeAddress(address, id);
        }
        return id;
    }

    private int patient(EmergencyRequest.Triage form) {
        boolean anonymous=form.anonymous();
        String phone=anonymous?null:form.phone();
        String selected = anonymous ? null : form.matchedPatientId();
        if (phone != null || selected != null) {
            var found=repository.lockByPhone(phone);
            if (found.size()>1) throw new IllegalArgumentException("Nhiều hồ sơ cùng số điện thoại. Vui lòng xác minh danh tính trước khi tiếp nhận theo số này.");
            if (selected != null && (found.isEmpty() || !selected.equals(found.getFirst().get("PatientID").toString())))
                throw new IllegalArgumentException("Hồ sơ đã thay đổi. Vui lòng tìm lại theo số điện thoại.");
            if (!found.isEmpty()) return existingPatient(found.getFirst(),form,selected != null);
        }
        String prefix=(anonymous?"CC-":"BN")+LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)+"-";
        int seq=repository.nextNumber(prefix);
        String code=prefix+String.format(Locale.ROOT,"%03d",seq);
        int age=Integer.parseInt(Objects.requireNonNullElse(form.age(),"30"));
        if(age<0) throw new IllegalArgumentException("Tuổi không hợp lệ.");
        return repository.insertPatient(code, Objects.requireNonNullElse(form.fullName(), anonymous ? "BN CẤP CỨU "+code : "Bệnh nhân Cấp cứu"),
                LocalDate.now().minusYears(age), Boolean.parseBoolean(form.gender()), phone,
                anonymous ? "Không rõ" : Objects.requireNonNullElse(form.address(),"Chưa rõ"),
                anonymous ? "Bệnh nhân cấp cứu - chưa xác định danh tính." : "Bệnh nhân cấp cứu.");
    }

    @Transactional
    public int triage(int employee,EmergencyRequest.Triage form) {
        var data=VitalSigns.parse(form.vitals());
        int doctor=Integer.parseInt(Objects.requireNonNullElse(form.doctorId(),"0"));
        data.put("doctor",doctor>0?doctor:employee);data.put("level",level(Integer.parseInt(form.triageLevel())));
        data.put("notes",form.triageNotes());data.put("vitals",observation(data));
        int patient=patient(form);data.put("patient",patient);
        int id=repository.insertRecord(data);
        int invoice=repository.insertInvoice(patient, id);
        repository.addEmergencyFee(invoice);
        return id;
    }

    @Transactional
    public void retriage(int id,int priority,String notes) {
        record(id,Access.CLINICAL);
        repository.retriage(id, level(priority), notes);
    }

    @Transactional
    public void identify(int id, int patient, EmergencyIdentity identity) {
        if(!Objects.equals(record(id,Access.CLINICAL).get("PatientID"),patient)) throw DoctorVisitService.missing();
        String name = identity.name();
        if(name==null) throw new IllegalArgumentException("Vui lòng nhập họ tên thật.");
        String dob = identity.dob();
        repository.identify(patient, name, dob == null ? null : InputRules.birthDate(LocalDate.parse(dob)), identity.gender(),
                identity.phone(), identity.address(), identity.citizenId());
    }

    @Transactional
    public void save(int id,EmergencyRequest.Examination form) {
        var row=record(id,Access.CLINICAL);
        String section=form.section();
        if (!section.equals("vitals") && !section.equals("clinical")) throw new IllegalArgumentException("Vui lòng chọn biểu mẫu cần lưu.");
        var data=section.equals("vitals")?VitalSigns.parse(form.vitals()):new HashMap<String,Object>();
        String history=Objects.toString(row.get("VitalSigns"),"");
        boolean clinical="clinical".equals(section);
        if (!clinical && List.of("BloodPressure","PulseRate","Temperature","SpO2").stream().anyMatch(k->data.get(k)!=null)) {
            history=(history.isBlank()?"":history+";")+observation(data);
        }
        if (!clinical) {
            int bytes=repository.vitalCapacity();
            if(bytes>=0 && history.length()>bytes/2) throw new IllegalArgumentException("Cột VitalSigns đã đầy. Chưa lưu lần đo mới; các lần đo trước vẫn còn nguyên.");
        }
        data.put("history",history);data.put("id",id);
        if (clinical) {
            data.put("Symptoms", form.symptoms());
            data.put("Diagnosis", form.diagnosis());
            data.put("Conclusion", form.conclusion());
            data.put("IcdCode", form.icdCode());
            data.put("Notes", form.notes());
            repository.saveClinical(data);
        } else {
            repository.saveVitals(data);
        }
    }

    public List<VitalObservation> history(int id) {
        String history=Objects.toString(record(id,Access.READ).get("VitalSigns"),"");
        List<VitalObservation> entries=new ArrayList<>();
        for(String entry:history.split(";")) {
            String[] parts=entry.split("\\|",-1);
            if(parts.length>=5) entries.add(new VitalObservation(parts[0], parts[1], parts[2], parts[3], parts[4]));
        }
        return entries;
    }

    @Transactional
    public void order(int id,int employee,int service,String note) {
        int invoice=(int)record(id,Access.BILLING).get("InvoiceID");
        var item=repository.service(service).stream().findFirst().orElseThrow(DoctorVisitService::missing);
        repository.addOrder(id, employee, service, note);
        repository.addServiceCharge(invoice, service, (String) item.get("ServiceName"), (BigDecimal) item.get("BasePrice"));
        billing.adjust(invoice,(BigDecimal)item.get("BasePrice"));
    }

    @Transactional
    public void deleteOrder(int id,int rsId) {
        int invoice=(int)record(id,Access.BILLING).get("InvoiceID");
        var item=repository.lockOrder(rsId, id).stream().findFirst().orElseThrow(DoctorVisitService::missing);
        if(!"Chờ thực hiện".equals(Objects.toString(item.get("Status"),"")))
            throw new IllegalArgumentException("Chỉ có thể hủy chỉ định khi dịch vụ chưa được thực hiện.");
        repository.deleteOrder(rsId, id);
        BigDecimal removed=repository.removeCharge(invoice, (int) item.get("ServiceID")).orElse(BigDecimal.ZERO);
        if(removed.signum()>0) billing.adjust(invoice,removed.negate());
    }

    @Transactional
    public void prescribe(int id,int employee, ClinicalPrescription prescription) {
        int invoice=(int)record(id,Access.BILLING).get("InvoiceID");
        billing.updatePrescription(employee,id,invoice, prescription, true, false);
    }

    @Transactional
    public void finish(int id,String action,EmergencyRequest.Disposition form) {
        var visit=record(id,Access.CLINICAL);
        String type,conclusion,note;Integer dept=null;
        String reason=form.transferReason();
        if ("Discharge".equals(action)) {
            type="Xuất viện";conclusion=form.conclusion();note="Xuất viện: "+Objects.toString(form.dischargeNotes(),"");
        } else if ("ChuyenKhoa".equals(form.transferType())) {
            dept=Integer.valueOf(form.targetDeptId());
            String name=repository.department(dept).orElseThrow(()->new IllegalArgumentException("Vui lòng chọn khoa tiếp nhận."));
            type="Nhập viện";conclusion="Chuyển viện nội bộ - Nhập viện khoa: "+name;
            note="Đã chuyển bệnh nhân #"+id+" nhập viện tại "+name+". Lý do: "+Objects.requireNonNullElse(reason,"Cấp cứu ổn định");
        } else if ("ChuyenVien".equals(form.transferType())) {
            String hospital=Objects.requireNonNullElse(form.targetHospital(),"Bệnh viện đa khoa tỉnh");
            type="Chuyển viện";conclusion="Chuyển viện tuyến trên: "+hospital;
            note="Đã chuyển bệnh nhân #"+id+" tới "+hospital+". Lý do: "+Objects.requireNonNullElse(reason,"Vượt quá khả năng chuyên môn");
        } else throw new IllegalArgumentException("Hình thức chuyển viện không hợp lệ.");
        repository.finish(id, type, conclusion, dept, note);
        if(CashierBilling.EMERGENCY.equals(visit.get("Status"))) {
            repository.closeInvoice(type, (int) visit.get("InvoiceID"), CashierBilling.EMERGENCY);
        }
    }
}
