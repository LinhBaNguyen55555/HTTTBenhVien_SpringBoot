package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.ServiceOrderRequest;
import com.benhvien.htttbenhvien.dto.response.ServiceOrderRow;
import com.benhvien.htttbenhvien.repository.RecordServiceRepository;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class RecordServiceDirectory {
    private final RecordServiceRepository repository;
    private final LabImageStorage images;
    public RecordServiceDirectory(RecordServiceRepository repository, LabImageStorage images) {
        this.repository=repository;
        this.images=images;
    }

    static Integer doctor(HospitalPrincipal user) {
        if(user.role()!=Workspace.DOCTOR) return null;
        if(user.employeeId()==null) throw DoctorVisitService.missing();
        return user.employeeId();
    }

    public Map<String,Object> page(HospitalPrincipal user,String search,String filter) {
        var rows = repository.search(doctor(user), search).stream().map(this::order)
                .filter(r -> filter.isBlank() || r.displayStatus().equals(state(filter))).toList();
        Map<String,Object> model=new HashMap<>();
        model.put("rows",rows);
        for(String st:List.of("Chờ thực hiện","Đang thực hiện","Đã có kết quả"))
            model.put(st.equals("Chờ thực hiện")?"pending":st.equals("Đang thực hiện")?"processing":"completed",
                    rows.stream().filter(r->st.equals(r.displayStatus())).count());
        return model;
    }
    public static String state(String status) {
        return switch(Objects.toString(status,"")){
            case "ChoThucHien","Pending","New","Mới" -> "Chờ thực hiện";
            case "DangThucHien","InProgress","Processing" -> "Đang thực hiện";
            case "HoanThanh","Hoàn thành","DaCoKetQua","Completed","Done" -> "Đã có kết quả";
            default -> Objects.toString(status,"");
        };
    }
    private ServiceOrderRow order(Map<String,Object> row) {
        String status = (String) row.get("Status");
        return new ServiceOrderRow((Integer) row.get("RsId"), (Integer) row.get("RecordID"),
                (Integer) row.get("ServiceID"), (Integer) row.get("DoctorID"), (String) row.get("ResultValue"),
                (String) row.get("ResultImages"), status, (String) row.get("ExecuteDate"),
                (String) row.get("dateShort"), (String) row.get("dateFull"), (String) row.get("PatientName"),
                (String) row.get("ServiceName"), (String) row.get("DoctorName"), state(status));
    }

    public ServiceOrderRow get(HospitalPrincipal user,int id,boolean lock) {
        var rows=repository.find(doctor(user), id, lock);
        if(rows.isEmpty()) throw DoctorVisitService.missing();
        return order(rows.getFirst());
    }

    public Map<String,Object> options(HospitalPrincipal user) {
        Integer scope=doctor(user);
        var records=repository.records(scope);
        var doctors=repository.doctors(scope);
        return Map.of("RecordId",records,"DoctorId",doctors,"ServiceId",repository.services());
    }

    private boolean billed(int record,int service) {
        return repository.billed(record, service)>0;
    }
    @Transactional
    public void save(HospitalPrincipal user,Integer id,ServiceOrderRequest f,List<MultipartFile> files) {
        var old = id == null ? null : get(user,id,true);
        int record=Integer.parseInt(f.recordId()),service=Integer.parseInt(f.serviceId()),doctor=Integer.parseInt(f.doctorId());
        Integer scope=doctor(user);
        if(scope!=null && (scope!=doctor || ((old == null || !Objects.equals(old.RecordID(),record)) &&
            repository.owns(record, scope)==0)))
            throw DoctorVisitService.missing();
        if(repository.doctorCount(doctor)==0
                && (old == null || !Objects.equals(old.DoctorID(),doctor))) throw new IllegalArgumentException("Vui lòng chọn bác sĩ thực hiện.");
        if(id!=null && (!Objects.equals(old.RecordID(),record) || !Objects.equals(old.ServiceID(),service))
                && billed((int)old.RecordID(),(int)old.ServiceID()))
            throw new IllegalArgumentException("Chỉ định đã có trên hóa đơn. Hãy điều chỉnh dịch vụ từ màn hình khám.");
        String img=f.resultImages();
        String raw=f.executeDate(),status=f.status();
        LocalDate date=raw==null || raw.isBlank()?null:LocalDate.parse(raw);
        if(status==null || status.isBlank()) status="Chờ thực hiện";
        if(id!=null && !state(old.Status()).equals(state(status)) && billed(record,service)){
            String previous=state(old.Status());
            if(previous.equals("Đã có kết quả") || previous.equals("Đang thực hiện") && !state(status).equals("Đã có kết quả"))
                throw new IllegalArgumentException("Chỉ định đang thực hiện hoặc đã có kết quả không thể chuyển về trạng thái chờ.");
            if(repository.canChange(record, service)==0)
                throw new IllegalArgumentException("Chỉ định đang chờ thanh toán. Vui lòng đối chiếu với quầy thu ngân.");
        }
        if(id!=null && Objects.equals(state(old.Status()),status)) status=old.Status();
        String previous = old == null ? null : old.ResultImages();
        boolean sameRecord = old != null && Objects.equals(record, old.RecordID());
        if (!Objects.equals(img, previous) || !sameRecord || (files != null && files.stream().anyMatch(file -> !file.isEmpty()))) {
            img = images.combine(img, sameRecord ? previous : null, files);
        }
        repository.save(id, record, service, doctor, f.resultValue(), img, status, date);
    }

    @Transactional
    public void delete(HospitalPrincipal user,int id) {
        var old=get(user,id,true);
        if(billed((int)old.RecordID(),(int)old.ServiceID()))
            throw new IllegalArgumentException("Chỉ định đã có trên hóa đơn. Hãy thu hồi từ màn hình khám để điều chỉnh số tiền.");
        repository.delete(id);
    }
}
