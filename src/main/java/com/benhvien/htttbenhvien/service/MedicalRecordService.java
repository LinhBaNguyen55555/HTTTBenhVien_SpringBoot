package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.MedicalRecordRequest;
import com.benhvien.htttbenhvien.dto.response.MedicalRecordRow;
import com.benhvien.htttbenhvien.repository.MedicalRecordRepository;
import com.benhvien.htttbenhvien.security.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MedicalRecordService {
    private final MedicalRecordRepository repository;
    public MedicalRecordService(MedicalRecordRepository repository) { this.repository=repository; }

    private int scope(HospitalPrincipal user) {
        if (user.role()!=Workspace.DOCTOR) return 0;
        if (user.employeeId()==null || user.employeeId()<1) throw DoctorVisitService.missing();
        return user.employeeId();
    }

    public List<MedicalRecordRow> find(String search,HospitalPrincipal user) {
        return repository.find(search, scope(user));
    }

    public MedicalRecordRow get(int id,HospitalPrincipal user) {
        return repository.get(id, scope(user)).stream().findFirst().orElseThrow(DoctorVisitService::missing);
    }

    public Map<String,Object> options(HospitalPrincipal user,MedicalRecordRow original) {
        var doctors=repository.doctors(scope(user), original == null ? null : original.DoctorId());
        return Map.of("patients",repository.patients(),
             "doctors",doctors,"codes",repository.codes(original == null ? null : original.IcdCode()));
    }

    private Map<String,Object> lock(int id,HospitalPrincipal user) {
        return repository.lock(id, scope(user)).stream().findFirst().orElseThrow(DoctorVisitService::missing);
    }

    private static Integer integer(String v) {return v==null?null:Integer.valueOf(v);}

    @Transactional
    public void save(Integer id, MedicalRecordRequest request, HospitalPrincipal user) {
        var old=id==null?Map.of():lock(id,user);
        var p = VitalSigns.recordValues(request);
        if(p.get("Symptoms")==null || p.get("Diagnosis")==null) throw new IllegalArgumentException("Vui lòng nhập triệu chứng và chẩn đoán.");
        Integer patient,doctor,appointment;
        try {
            patient = integer(request.patientId());
            doctor = integer(request.doctorId());
            appointment = integer(request.appointmentId());
            p.put("VisitDate",request.visitDate() == null ? LocalDate.now() : LocalDate.parse(request.visitDate()));
        } catch(NumberFormatException|java.time.format.DateTimeParseException ex) {
            throw new IllegalArgumentException("Vui lòng kiểm tra ngày khám, mã lịch hẹn và các chỉ số sinh tồn.");
        }
        if(patient==null || doctor==null || (scope(user)!=0 && !doctor.equals(scope(user))))
            throw new IllegalArgumentException("Vui lòng chọn bệnh nhân và bác sĩ phụ trách hợp lệ.");
        if (repository.validDoctor(doctor, (Integer) old.get("DoctorID"), scope(user))!=1)
            throw new IllegalArgumentException("Bác sĩ không có trong danh sách.");
        if (id!=null && !patient.equals(old.get("PatientID")) &&
            repository.invoiceCount(id)>0)
            throw new IllegalArgumentException("Không thể đổi bệnh nhân của bệnh án đã có hóa đơn.");
        if (appointment!=null && repository.matches(appointment, doctor, patient)!=1)
            throw new IllegalArgumentException("Lịch hẹn không thuộc bệnh nhân và bác sĩ đã chọn.");
        if (p.get("IcdCode")!=null && repository.validCode(request.icdCode(), (String) old.get("ICD_Code"))!=1)
            throw new IllegalArgumentException("Mã ICD không còn khả dụng.");
        p.put("PatientId",patient);p.put("DoctorId",doctor);p.put("AppointmentId",appointment);
        if(id==null) {
            repository.insert(p);
        } else {
            repository.update(id, p);
        }
    }

    @Transactional
    public void delete(int id,HospitalPrincipal user) {
        lock(id,user);
        repository.delete(id);
    }
}
