package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.DoctorScheduleRequest;
import com.benhvien.htttbenhvien.dto.response.DoctorScheduleRow;
import com.benhvien.htttbenhvien.dto.response.StaffOption;
import com.benhvien.htttbenhvien.repository.DoctorScheduleRepository;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DoctorScheduleService {
    private final DoctorScheduleRepository repository;
    public DoctorScheduleService(DoctorScheduleRepository repository) {this.repository=repository;}

    public List<StaffOption> doctors() {
        return repository.doctors();
    }

    public List<DoctorScheduleRow> list(LocalDate date,Integer doctor) {
        return repository.list(date, doctor);
    }

    public List<DoctorScheduleRow> personal(int doctor) {
        return repository.personal(doctor);
    }

    public DoctorScheduleRow get(int id) {
        return repository.byId(id).stream().findFirst().orElseThrow(DoctorVisitService::missing);
    }

    @Transactional
    public void save(Integer id,DoctorScheduleRequest form) {
        int doctor,capacity;
        LocalDate date;
        try {
            doctor=Integer.parseInt(form.doctorId());
            capacity=Integer.parseInt(form.maxAppointments());
            date=LocalDate.parse(form.workDate());
        } catch (NumberFormatException|java.time.format.DateTimeParseException ex) {
            throw new IllegalArgumentException("Vui lòng kiểm tra bác sĩ, ngày làm việc và giới hạn số ca khám.");
        }
        boolean past = date.isBefore(LocalDate.now());
        if (past && id == null)
            throw new IllegalArgumentException("Không thể tạo ca trực cho ngày đã qua.");
        String shift=form.shiftType(),notes=form.notes();
        if (!Set.of("Sáng","Chiều","Tối").contains(shift) || capacity<1 || (notes!=null && notes.length()>255))
            throw new IllegalArgumentException("Vui lòng kiểm tra ca trực, giới hạn số ca khám và ghi chú.");
        if (repository.doctorCount(doctor)==0)
            throw new IllegalArgumentException("Vui lòng chọn bác sĩ trong danh sách.");
        if (id != null) {
            if (repository.lock(id).isEmpty()) throw DoctorVisitService.missing();
            var existing = get(id);
            boolean moved = doctor != existing.DoctorID() || !date.toString().equals(existing.WorkDate())
                    || !shift.equals(existing.ShiftType());
            if (past && moved)
                throw new IllegalArgumentException("Không thể chuyển ca trực sang ngày đã qua.");
            if (existing.booked() > 0 && moved)
                throw new IllegalArgumentException("Ca đã có lịch hẹn, không thể thay đổi bác sĩ, ngày hoặc buổi trực.");
            if (capacity < existing.booked())
                throw new IllegalArgumentException("Giới hạn không được thấp hơn số lịch hẹn đang có.");
        }
        var conflicts=repository.conflicts(doctor, date, shift);
        if (conflicts.stream().anyMatch(other->!other.equals(id)))
            throw new IllegalArgumentException("Bác sĩ này đã có lịch làm việc trong ca và ngày được chọn.");
        repository.save(id, doctor, date, shift, capacity, form.available(), notes);
    }

    @Transactional
    public void delete(int id) {
        repository.delete(id);
    }
}
