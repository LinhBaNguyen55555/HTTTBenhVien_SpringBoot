package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.AppointmentNotifications;
import com.benhvien.htttbenhvien.entity.*;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PatientProfileRepository {
    private final EntityManager em;
    private final JdbcClient db;

    public Patient find(int id) {
        return em.find(Patient.class, id);
    }

    public boolean identifiersInUse(int owner, String citizen, String insurance) {
        return !em.createQuery("""
                    select p.patientId from Patient p where p.patientId <> :owner
                    and (p.citizenId = :citizen or p.bhytCode = :insurance)
                    """, Integer.class).setParameter("owner",owner).setParameter("citizen",citizen)
                    .setParameter("insurance",insurance).setMaxResults(1).getResultList().isEmpty();
    }

    public List<Patient> family(int owner) {
        return em.createQuery("""
                from Patient p where p.patientId=:owner or p.createdByPatient.patientId=:owner
                order by case when p.patientId=:owner then 0 else 1 end, p.fullName
                """, Patient.class).setParameter("owner", owner).getResultList();
    }

    public List<MedicalRecord> history(int id) {
        return em.createQuery("""
                from MedicalRecord r left join fetch r.icdEntry join fetch r.doctor
                where r.patient.patientId=:id order by r.visitDate desc
                """, MedicalRecord.class).setParameter("id", id).getResultList();
    }

    public List<Appointment> appointments(int id) {
        return em.createQuery("""
                from Appointment a left join fetch a.doctor where a.patient.patientId=:id order by a.appDate desc
                """, Appointment.class).setParameter("id", id).getResultList();
    }

    public long visits(int id) {
        return em.createQuery("select count(r) from MedicalRecord r where r.patient.patientId=:id", Long.class)
                .setParameter("id", id).getSingleResult();
    }

    public long prescriptionCount(int id) {
        return em.createQuery("select count(p) from Prescription p where p.record.patient.patientId=:id", Long.class)
                .setParameter("id", id).getSingleResult();
    }

    public Optional<MedicalRecord> record(int id) {
        return em.createQuery("""
                from MedicalRecord r join fetch r.patient join fetch r.doctor left join fetch r.icdEntry where r.recordId=:id
                """, MedicalRecord.class).setParameter("id", id).getResultStream().findFirst();
    }

    public List<Prescription> prescriptions(int id) {
        return em.createQuery("from Prescription p where p.record.recordId=:id order by p.prescriptionId",Prescription.class)
                .setParameter("id",id).getResultList();
    }

    public List<PrescriptionDetail> lines(int id) {
        return em.createQuery("""
                from PrescriptionDetail d join fetch d.medicine where d.prescription.record.recordId=:id
                order by d.prescription.prescriptionId, d.medicine.medicineId
                """,PrescriptionDetail.class).setParameter("id",id).getResultList();
    }

    public record ServiceRow(RecordService result, String doctorName) {}

    public List<ServiceRow> services(int id) {
        return em.createQuery("""
                select s, e.fullName from RecordService s join fetch s.service
                left join Employee e on e.empId=s.doctorId where s.record.recordId=:id order by s.rsId
                """,Object[].class).setParameter("id",id).getResultList().stream()
                .map(row -> new ServiceRow((RecordService) row[0], (String) row[1])).toList();
    }

    public List<AppointmentNotifications.Notice> notifications(int owner) {
        return db.sql("""
                SELECT a.AppID appointmentId,p.PatientID patientId,p.FullName patientName,
                       CONVERT(varchar(10),a.AppDate,103) date,a.TimeSlot time,
                       COALESCE(e.FullName,N'Bác sĩ phòng khám') doctorName,a.Status status
                FROM dbo.Appointments a JOIN dbo.Patients p ON p.PatientID=a.PatientID LEFT JOIN dbo.Employees e ON e.EmpID=a.DoctorID
                WHERE (p.PatientID=:owner OR p.CreatedByPatientId=:owner) AND a.AppDate>=CONVERT(date,GETDATE())
                AND a.Status IN ('Confirmed','DaXacNhan',N'Đã xác nhận',N'Xác nhận') ORDER BY a.AppDate DESC
                """).param("owner",owner).query(AppointmentNotifications.Notice.class).list();
    }
}
