package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.entity.*;
import jakarta.persistence.EntityManager;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class PatientProfileService {
    private final EntityManager em;

    public PatientProfileService(EntityManager em) {
        this.em = em;
    }

    public Patient member(int owner, int id) {
        var patient = em.find(Patient.class, id);
        if (patient == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (owner != id && (patient.getCreatedByPatient() == null || patient.getCreatedByPatient().getPatientId() != owner)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return patient;
    }

    public List<Patient> family(int owner) {
        return em.createQuery("""
                from Patient p where p.patientId=:owner or p.createdByPatient.patientId=:owner
                order by case when p.patientId=:owner then 0 else 1 end, p.fullName
                """, Patient.class).setParameter("owner", owner).getResultList();
    }

    public List<MedicalRecord> history(int owner, int id) {
        member(owner, id);
        return em.createQuery("""
                from MedicalRecord r left join fetch r.icdEntry join fetch r.doctor
                where r.patient.patientId=:id order by r.visitDate desc
                """, MedicalRecord.class).setParameter("id", id).getResultList();
    }

    public Map<String,Object> overview(int owner, int id) {
        var patient = member(owner, id);
        var appointments = em.createQuery("""
                from Appointment a left join fetch a.doctor where a.patient.patientId=:id order by a.appDate desc
                """, Appointment.class).setParameter("id", id).getResultList();
        var visits = em.createQuery("select count(r) from MedicalRecord r where r.patient.patientId=:id", Long.class)
                .setParameter("id", id).getSingleResult();
        var prescriptions = em.createQuery("select count(p) from Prescription p where p.record.patient.patientId=:id", Long.class)
                .setParameter("id", id).getSingleResult();
        return Map.of("patient",patient,"appointments",appointments,"pendingStatuses",AppointmentService.PENDING,"visitCount",visits,"prescriptionCount",prescriptions);
    }

    public Map<String,Object> record(int owner, int id) {
        var record = em.createQuery("""
                from MedicalRecord r join fetch r.patient join fetch r.doctor left join fetch r.icdEntry where r.recordId=:id
                """, MedicalRecord.class).setParameter("id", id).getResultStream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        member(owner, record.getPatient().getPatientId());
        var prescriptions = em.createQuery("from Prescription p where p.record.recordId=:id order by p.prescriptionId",Prescription.class)
                .setParameter("id",id).getResultList();
        var lines = em.createQuery("""
                from PrescriptionDetail d join fetch d.medicine where d.prescription.record.recordId=:id
                order by d.prescription.prescriptionId, d.medicine.medicineId
                """,PrescriptionDetail.class).setParameter("id",id).getResultList()
                .stream().collect(Collectors.groupingBy(d -> d.getPrescription().getPrescriptionId()));
        var services = em.createQuery("""
                select s, e.fullName from RecordService s join fetch s.service
                left join Employee e on e.empId=s.doctorId where s.record.recordId=:id order by s.rsId
                """,Object[].class).setParameter("id",id).getResultList().stream()
                .map(row -> new ServiceResult((RecordService) row[0], (String) row[1])).toList();
        Map<Integer,String> prescriptionLabels = new HashMap<>();
        for (var prescription : prescriptions) {
            String state = PrescriptionDirectory.state(prescription.getStatus());
            String label = switch (state) {
                case "DaCapPhat" -> "Đã cấp phát thuốc";
                case "ChoCapPhat" -> "Chờ cấp phát";
                case "Huy" -> "Đã hủy";
                case "" -> "Chưa cập nhật";
                default -> state;
            };
            prescriptionLabels.put(prescription.getPrescriptionId(),label);
        }
        return Map.of("record",record,"patient",record.getPatient(),"prescriptions",prescriptions,"prescriptionLabels",prescriptionLabels,
                "detailsByPrescription",lines,"services",services);
    }

    public record ServiceResult(RecordService result, String doctorName) {
        public String statusLabel() {
            String status = RecordServiceDirectory.state(result.getStatus());
            return switch (status) {
                case "", "Chờ thực hiện" -> "Đang chờ";
                case "DaThucHien" -> "Đã thực hiện";
                case "Huy", "DaHuy", "Cancelled", "Canceled" -> "Đã hủy";
                default -> status;
            };
        }

        public List<String> images() {
            return LabResultAccess.released(result.getStatus())
                    ? ResultImageLinks.read(result.getResultImages()) : List.of();
        }
    }
}
