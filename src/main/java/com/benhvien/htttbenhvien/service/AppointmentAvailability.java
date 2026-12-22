package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.repository.AppointmentRepository.Current;
import com.benhvien.htttbenhvien.repository.AppointmentRepository.Schedule;
import com.benhvien.htttbenhvien.repository.AppointmentRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Called inside the transaction that saves the appointment, before changing a patient profile. */
@Component
@RequiredArgsConstructor
class AppointmentAvailability {
    private final AppointmentRepository appointments;

    Integer online(int doctor, LocalDate day, String slot, String requestedId, Integer patient) {
        var shifts = appointments.lockDay(doctor, day);
        // Keep the original hourly booking policy for days without a published roster.
        Schedule shift = null;
        if (!shifts.isEmpty() || !requestedId.isBlank()) {
            String period = slot.compareTo("12:00") < 0 ? "Sáng" : "Chiều";
            var matching = shifts.stream().filter(s -> period.equals(s.ShiftType())).toList();
            if (matching.size() != 1 || (!requestedId.isBlank()
                    && !matching.getFirst().ScheduleID().toString().equals(requestedId))) {
                throw new IllegalArgumentException("Ca trực không phù hợp với giờ khám. Vui lòng chọn lại.");
            }
            shift = matching.getFirst();
        }
        check(doctor, day, slot, patient, null, shift, false);
        return shift == null ? null : shift.ScheduleID();
    }

    void staff(Integer id, Current old, Schedule shift, String slot, int patient, String status) {
        boolean sameShift = shift.ScheduleID().equals(old.ScheduleID());
        boolean retainsPlace = sameShift && !AppointmentService.CANCELLED.contains(Objects.toString(old.Status(), ""));
        boolean unchanged = sameShift && Objects.equals(old.PatientID(), patient) && Objects.equals(old.TimeSlot(), slot);
        // Staff can still cancel or annotate an existing visit after the shift closes.
        if (unchanged && (retainsPlace || AppointmentService.CANCELLED.contains(status))) return;
        check(shift.DoctorID(), shift.WorkDate().toLocalDate(), slot, patient, id, shift, retainsPlace);
    }

    private void check(int doctor, LocalDate day, String slot, Integer patient, Integer exclude,
                       Schedule shift, boolean retainsPlace) {
        if (!day.atTime(LocalTime.parse(slot)).isAfter(LocalDateTime.now()))
            throw new IllegalArgumentException("Vui lòng chọn khung giờ khám còn hiệu lực.");
        if (shift != null) {
            if (!Boolean.TRUE.equals(shift.IsAvailable()))
                throw new IllegalArgumentException("Ca trực đã đóng. Vui lòng chọn ca khác.");
            if (!retainsPlace && shift.MaxAppointments() != null && shift.booked() >= shift.MaxAppointments())
                throw new IllegalArgumentException("Ca trực đã đủ số lượt khám. Vui lòng chọn ca khác.");
        }
        var usage = appointments.lockSlot(doctor, day, slot, patient, exclude, AppointmentService.CANCELLED);
        if (usage.total() >= 15)
            throw new IllegalArgumentException("Khung giờ đã đủ 15 người, vui lòng chọn giờ khác.");
        if (usage.samePatient() > 0)
            throw new IllegalArgumentException("Bệnh nhân đã có lịch với bác sĩ này trong khung giờ đã chọn.");
    }
}
