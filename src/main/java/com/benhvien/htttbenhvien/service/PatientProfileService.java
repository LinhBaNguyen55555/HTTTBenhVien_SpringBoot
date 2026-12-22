package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.response.AppointmentNotifications;
import com.benhvien.htttbenhvien.dto.response.PatientProfile;
import com.benhvien.htttbenhvien.dto.response.PatientRecordPage.*;
import com.benhvien.htttbenhvien.dto.response.PatientRecordPage;
import com.benhvien.htttbenhvien.dto.response.ProfileOverview.Doctor;
import com.benhvien.htttbenhvien.dto.response.ProfileOverview;
import com.benhvien.htttbenhvien.entity.*;
import com.benhvien.htttbenhvien.repository.PatientProfileRepository;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class PatientProfileService {
    private final PatientProfileRepository profiles;

    public PatientProfileService(PatientProfileRepository profiles) {
        this.profiles = profiles;
    }

    private Patient authorized(int owner, int id) {
        var patient = profiles.find(id);
        if (patient == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (owner != id && (patient.getCreatedByPatient() == null || patient.getCreatedByPatient().getPatientId() != owner)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return patient;
    }

    public PatientProfile member(int owner, int id) {
        Patient p = authorized(owner, id);
        return new PatientProfile(p.getPatientId(), p.getFullName(), p.getDateOfBirth(), p.getGender(),
                p.getAddress(), p.getPhone(), p.getBhytCode(), p.getAvatarUrl(), p.getPatientCode(), p.getEmail(),
                p.getCitizenId(), p.getPersonalMedicalHistory(), p.getOccupation(), p.getWorkplaceOrSchool());
    }

    public List<PatientProfile.Member> family(int owner) {
        return profiles.family(owner).stream()
                .map(p -> new PatientProfile.Member(p.getPatientId(), p.getFullName())).toList();
    }

    private Doctor doctor(Employee e) {
        return e == null ? null : new Doctor(e.getFullName(), e.getSpecialty());
    }

    private Disease disease(IcdDictionary entry) {
        return entry == null ? null : new Disease(entry.getIcdCode(), entry.getDiseaseName());
    }

    public List<History> history(int owner, int id) {
        authorized(owner, id);
        return profiles.history(id).stream().map(r -> new History(r.getRecordId(), r.getVisitDate(),
                doctor(r.getDoctor()), disease(r.getIcdEntry()))).toList();
    }

    public ProfileOverview overview(int owner, int id) {
        var patient = member(owner, id);
        var appointments = profiles.appointments(id).stream().map(a -> new ProfileOverview.Visit(a.getAppDate(),
                a.getTimeSlot(), doctor(a.getDoctor()), a.getReason(), a.getStatus())).toList();
        return new ProfileOverview(patient, appointments, AppointmentService.PENDING,
                profiles.visits(id), profiles.prescriptionCount(id));
    }

    public PatientRecordPage record(int owner, int id) {
        var record = profiles.record(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var patient = member(owner, record.getPatient().getPatientId());
        var details = new RecordDetails(record.getRecordId(), record.getVisitDate(), doctor(record.getDoctor()),
                disease(record.getIcdEntry()), record.getRecordType(), record.getBloodPressure(), record.getPulseRate(),
                record.getTemperature(), record.getSpO2(), record.getHeight(), record.getWeight(), record.getSymptoms(),
                record.getConclusion(), record.getNotes());
        var prescriptions = profiles.prescriptions(id);
        var lines = profiles.lines(id).stream().collect(Collectors.groupingBy(
                d -> d.getPrescription().getPrescriptionId(), Collectors.mapping(this::line, Collectors.toList())));
        var services = profiles.services(id).stream().map(this::serviceResult).toList();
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
        var items = prescriptions.stream().map(p -> new PrescriptionItem(
                p.getPrescriptionId(), p.getCreateDate(), p.getNote())).toList();
        return new PatientRecordPage(details, patient, items, prescriptionLabels, lines, services);
    }

    private Line line(PrescriptionDetail detail) {
        var med = detail.getMedicine();
        return new Line(new MedicineItem(med.getMedicineName(), med.getActiveIngredient(), med.getUnit()),
                detail.getQuantity(), detail.getDosage());
    }

    private ServiceResult serviceResult(PatientProfileRepository.ServiceRow row) {
        var result = row.result();
        String status = RecordServiceDirectory.state(result.getStatus());
        String label = switch (status) {
            case "", "Chờ thực hiện" -> "Đang chờ";
            case "DaThucHien" -> "Đã thực hiện";
            case "Huy", "DaHuy", "Cancelled", "Canceled" -> "Đã hủy";
            default -> status;
        };
        List<String> images = LabResultAccess.released(result.getStatus())
                ? ResultImageLinks.read(result.getResultImages()) : List.of();
        var item = new ServiceItem(result.getService().getServiceName());
        return new ServiceResult(new Result(item, result.getExecuteDate(), result.getResultValue()),
                row.doctorName(), label, images);
    }

    public AppointmentNotifications notifications(int owner) {
        return new AppointmentNotifications(true, profiles.notifications(owner));
    }
}
