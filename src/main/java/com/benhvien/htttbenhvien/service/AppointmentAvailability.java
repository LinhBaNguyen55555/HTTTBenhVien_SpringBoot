package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.repository.AppointmentRepository.Current;
import com.benhvien.htttbenhvien.repository.AppointmentRepository.Schedule;
import com.benhvien.htttbenhvien.repository.AppointmentRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Shares slot rules between the availability display and transactional booking checks. */
@Component
@RequiredArgsConstructor
public class AppointmentAvailability {
    private final AppointmentRepository appointments;

    private static final List<String> DEFAULT_HOURS =
            List.of("07:00","08:00","09:00","10:00","11:00","13:00","14:00","15:00","16:00");

    public record TimeOption(String value, String label, Integer scheduleId) {}

    private static List<String> times(Schedule shift) {
        return AppointmentService.SLOTS.getOrDefault(shift.ShiftType(), List.of());
    }

    private static TimeOption option(String start, Schedule shift) {
        var end = LocalTime.parse(start).plusMinutes(shift == null ? 60 : 30);
        return new TimeOption(start, start + " - " + end, shift == null ? null : shift.ScheduleID());
    }

    List<TimeOption> options(int doctor, LocalDate day) {
        var now = LocalDateTime.now();
        if (day.isBefore(now.toLocalDate())) return List.of();
        var shifts = appointments.day(doctor, day);
        var full = appointments.fullSlots(doctor, day, AppointmentService.CANCELLED);
        Stream<TimeOption> slots = shifts.isEmpty()
                ? DEFAULT_HOURS.stream().map(time -> option(time, null))
                : shifts.stream().filter(s -> Boolean.TRUE.equals(s.IsAvailable()))
                    .filter(s -> s.MaxAppointments() == null || s.booked() < s.MaxAppointments())
                    .flatMap(s -> times(s).stream().map(time -> option(time, s)));
        return slots.filter(s -> !full.contains(s.value()) && day.atTime(LocalTime.parse(s.value())).isAfter(now))
                .sorted(java.util.Comparator.comparing(TimeOption::value)).toList();
    }

    // Chỉ dùng khung giờ mặc định khi bác sĩ chưa công bố bất kỳ ca nào trong ngày.
    private Schedule resolve(List<Schedule> shifts, String slot, String requestedId) {
        if (shifts.isEmpty() && requestedId.isBlank()) {
            if (!DEFAULT_HOURS.contains(slot))
                throw new IllegalArgumentException("Vui lòng chọn khung giờ khám còn hiệu lực.");
            return null;
        }
        var matching = shifts.stream().filter(s -> times(s).contains(slot)).toList();
        if (matching.size() != 1 || (!requestedId.isBlank()
                && !matching.getFirst().ScheduleID().toString().equals(requestedId)))
            throw new IllegalArgumentException("Ca trực không phù hợp với giờ khám. Vui lòng chọn lại.");
        return matching.getFirst();
    }

    boolean canConfirm(Integer doctor, LocalDate day, String slot, Integer id) {
        if (doctor == null || day == null || slot == null || day.isBefore(LocalDate.now())) return false;
        var shifts = appointments.lockDay(doctor, day);
        if (shifts.isEmpty()) return id == null && DEFAULT_HOURS.contains(slot);
        return shifts.stream().anyMatch(s -> (id == null || id.equals(s.ScheduleID()))
                && times(s).contains(slot) && Boolean.TRUE.equals(s.IsAvailable()));
    }

    Integer online(int doctor, LocalDate day, String slot, String requestedId, Integer patient) {
        var shift = resolve(appointments.lockDay(doctor, day), slot, requestedId);
        check(doctor, day, slot, patient, null, shift, false);
        return shift == null ? null : shift.ScheduleID();
    }

    void staff(Integer id, Current old, Schedule shift, String slot, int patient, String status) {
        boolean sameShift = shift.ScheduleID().equals(old.ScheduleID());
        boolean retainsPlace = sameShift && !AppointmentService.CANCELLED.contains(Objects.toString(old.Status(), ""));
        boolean unchanged = sameShift && Objects.equals(old.PatientID(), patient) && Objects.equals(old.TimeSlot(), slot);
        if ("Confirmed".equals(status) && "New".equals(AppointmentService.statusKey(old.Status()))
                && (!Boolean.TRUE.equals(shift.IsAvailable()) || !times(shift).contains(slot)
                    || shift.WorkDate().toLocalDate().isBefore(LocalDate.now())))
            throw new IllegalArgumentException("Không thể xác nhận lịch vì ca trực đã đóng hoặc không phù hợp.");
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
