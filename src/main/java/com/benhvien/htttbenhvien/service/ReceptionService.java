package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.WalkInRequest;
import com.benhvien.htttbenhvien.dto.response.ReceptionBoard;
import com.benhvien.htttbenhvien.repository.ReceptionRepository;
import com.benhvien.htttbenhvien.validation.InputRules;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReceptionService {
    private final ReceptionRepository repository;
    public ReceptionService(ReceptionRepository repository) { this.repository=repository; }

    public ReceptionBoard dashboard(LocalDateTime now) {
        LocalDate today=now.toLocalDate(), tomorrow=today.plusDays(1);
        repository.expire(now.getHour() >= 21 ? tomorrow : today);
        return overview(now);
    }

    @Transactional(readOnly = true)
    public ReceptionBoard overview(LocalDateTime now) {
        LocalDate today=now.toLocalDate(), tomorrow=today.plusDays(1);
        var appointments=repository.appointments(today, tomorrow, now, AppointmentService.CANCELLED);
        var walkins=repository.walkIns(today, tomorrow);
        var daily = appointments.stream().filter(a -> a.today() == 1).toList();
        return new ReceptionBoard(appointments, walkins, doctors(today), daily.size(),
                appointments.stream().filter(a -> "pending".equals(a.state())).count(),
                walkins.size() + daily.stream().filter(a -> "checked".equals(a.state())).count(),
                daily.stream().filter(a -> "cancelled".equals(a.state())).count());
    }

    private List<ReceptionBoard.Doctor> doctors(LocalDate today) {
        var doctors=repository.onDuty(today);
        return doctors.isEmpty()?repository.doctors():doctors;
    }

    public int confirmAll() {
        return repository.confirmAll(LocalDate.now());
    }

    public void confirm(int id) {
        if (repository.confirm(id)==0)
            throw new IllegalArgumentException("Lịch hẹn không còn chờ xác nhận.");
    }

    public void cancel(int id,String reason) {
        if(repository.cancel(id, reason)==0) throw new IllegalArgumentException("Lịch hẹn không còn có thể hủy.");
    }

    private void requireDoctor(int id) {
        if (doctors(LocalDate.now()).stream().noneMatch(d->d.EmpID() == id))
            throw new IllegalArgumentException("Vui lòng chọn bác sĩ có trong danh sách tiếp nhận.");
    }

    public void checkIn(int id,int doctor) {
        requireDoctor(doctor);
        int recorded=repository.checkIn(id, doctor);
        if(recorded==0) throw new IllegalArgumentException("Lịch hẹn đã được tiếp nhận hoặc chưa được xác nhận.");
        repository.markArrived(id);
    }

    public void walkIn(WalkInRequest request) {
        String name = request.name(), phone = request.phone();
        int doctor = request.doctor();
        if (name.isEmpty() || phone.isEmpty()) throw new IllegalArgumentException("Vui lòng nhập họ tên và số điện thoại.");
        InputRules.birthDate(request.dob());
        String email = InputRules.optionalEmail(request.email());
        requireDoctor(doctor);
        var patients=repository.lockByPhone(phone);
        if(patients.size()>1) throw new IllegalArgumentException("Có nhiều hồ sơ cùng số điện thoại. Vui lòng kiểm tra danh sách bệnh nhân trước khi tiếp nhận.");
        Map<String,Object> values=new HashMap<>();
        values.put("name", name);
        values.put("phone", phone);
        values.put("dob", request.dob());
        values.put("gender", request.gender());
        values.put("Address", request.address());
        values.put("CitizenId", request.citizenId());
        values.put("Email", email);
        values.put("Occupation", request.occupation());
        values.put("WorkplaceOrSchool", request.workplace());
        values.put("BhytCode", request.insurance());
        int id;
        if(patients.isEmpty()) {
            id=repository.insertPatient(values);
        } else {
            id=patients.getFirst();
            int updated=repository.updatePatient(values, id);
            if (updated == 0) throw new IllegalArgumentException(
                    "Thông tin khác hồ sơ cùng số điện thoại. Vui lòng xác minh trong danh sách bệnh nhân trước khi tiếp nhận.");
        }
        repository.insertVisit(id, doctor, request.reason());
    }
}
