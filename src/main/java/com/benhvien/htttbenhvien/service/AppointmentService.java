package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.AppointmentRequest;
import com.benhvien.htttbenhvien.dto.response.AppointmentDetails;
import com.benhvien.htttbenhvien.dto.response.AppointmentOptions;
import com.benhvien.htttbenhvien.dto.response.AppointmentRow;
import com.benhvien.htttbenhvien.repository.AppointmentRepository.Current;
import com.benhvien.htttbenhvien.repository.AppointmentRepository;
import com.benhvien.htttbenhvien.security.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppointmentService {
    static final Set<String> PENDING = Set.of("Pending","Chờ xác nhận","New","Mới","Đang chờ","ChoXacNhan");
    static final Set<String> CANCELLED = Set.of("Cancelled","Canceled","Huy","DaHuy","Đã hủy");
    private static final Map<String,Set<String>> STATUS_GROUPS = Map.of(
            "New", PENDING,
            "Confirmed", Set.of("Confirmed","DaXacNhan","Đã xác nhận","Xác nhận"),
            "CheckedIn", Set.of("CheckedIn","Đã tiếp nhận"),
            "Completed", Set.of("Completed","Hoàn thành","Đã hoàn thành"),
            "Cancelled", CANCELLED);

    public static String statusKey(String status) {
        if (status == null) return "";
        for (var group : STATUS_GROUPS.entrySet())
            if (group.getValue().contains(status)) return group.getKey();
        return status;
    }

    private final AppointmentRepository appointments;
    static final Map<String,List<String>> SLOTS=Map.of(
            "Sáng",List.of("07:30","08:00","08:30","09:00","09:30","10:00","10:30","11:00"),
            "Chiều",List.of("13:30","14:00","14:30","15:00","15:30","16:00","16:30","17:00"),
            "Tối",List.of("18:00","18:30","19:00","19:30","20:00","20:30"));

    private final AppointmentAvailability availability;

    public AppointmentService(AppointmentRepository appointments, AppointmentAvailability availability) {
        this.appointments = appointments;
        this.availability = availability;
    }

    private static int scope(HospitalPrincipal user) {
        if (user.role()!=Workspace.DOCTOR) return 0;
        if (user.employeeId()==null || user.employeeId()<1) throw DoctorVisitService.missing();
        return user.employeeId();
    }

    public List<AppointmentRow> list(String search,String status,HospitalPrincipal user) {
        String key = statusKey(status);
        Set<String> states = key.isBlank() ? Set.of() : STATUS_GROUPS.getOrDefault(key, Set.of(key));
        return appointments.list(search, states, scope(user)).stream()
                    .map(a -> new AppointmentRow(a.AppId(), a.PatientId(), a.DoctorID(), a.patientName(), a.Phone(),
                            a.doctorName(), a.Specialty(), PublicDirectory.avatarPath(a.AvatarUrl()), a.date(),
                            a.TimeSlot(), a.Reason(), statusKey(a.Status()))).toList();
    }

    public AppointmentDetails get(int id,HospitalPrincipal user) {
        return appointments.get(id, scope(user)).orElseThrow(DoctorVisitService::missing);
    }

    public AppointmentOptions options(boolean edit, Integer selected, HospitalPrincipal user) {
        return appointments.options(edit, selected, scope(user));
    }

    public List<String> slots(int scheduleId,HospitalPrincipal user) {
        return appointments.shift(scheduleId, scope(user))
                 .map(shift->SLOTS.getOrDefault(shift,List.of())).orElse(List.of());
    }

    private Current lock(int id,HospitalPrincipal user) {
        return appointments.lock(id, scope(user)).orElseThrow(DoctorVisitService::missing);
    }

    @Transactional
    public void save(Integer id, AppointmentRequest form, HospitalPrincipal user) {
        var old = id == null ? new Current(null, null, null, null) : lock(id, user);
        String which = form.scheduleId(), slot = form.timeSlot(), status = form.status();
        String reason = form.reason(), notes = form.notes();
        if (id != null && "Cancelled".equals(status)) {
            // Hủy trên chính lịch đã khóa, kể cả lịch web cũ chưa được gắn mã ca.
            if (!Set.of("New","Confirmed","Cancelled").contains(statusKey(old.Status())))
                throw new IllegalArgumentException("Không thể hủy lịch đã tiếp nhận hoặc hoàn thành.");
            if (notes.length()>255) throw new IllegalArgumentException("Ghi chú không được vượt quá 255 ký tự.");
            appointments.cancel(id, notes);
            return;
        }
        if (reason.isBlank() || reason.length()>255) throw new IllegalArgumentException("Vui lòng nhập lý do khám (tối đa 255 ký tự).");
        if (!Set.of("New","Confirmed","Completed","Cancelled").contains(status) && !Objects.equals(status,old.Status()))
            throw new IllegalArgumentException("Trạng thái lịch hẹn không hợp lệ.");
        var schedule=appointments.lockSchedule(which, scope(user)).orElseThrow(()->new IllegalArgumentException("Vui lòng chọn ca trực hợp lệ."));
        boolean same=Objects.equals(old.ScheduleID(),schedule.ScheduleID());
        if (!SLOTS.getOrDefault(schedule.ShiftType(),List.of()).contains(slot) && !(same && Objects.equals(slot,old.TimeSlot())))
            throw new IllegalArgumentException("Vui lòng chọn khung giờ của ca trực.");
        int patient=appointments.patient(form.patientId()).orElseThrow(()->new IllegalArgumentException("Vui lòng chọn bệnh nhân."));
        availability.staff(id, old, schedule, slot, patient, status);
        if (id==null) {
            int last=appointments.lastNumber(schedule.ScheduleID());
            int count=appointments.count(schedule.ScheduleID());
            notes="[STT: "+(Math.max(count,last)+1)+"] "+notes;
        }
        if (notes.length()>255) throw new IllegalArgumentException("Ghi chú cùng số thứ tự không được vượt quá 255 ký tự.");
        appointments.save(id, patient, schedule, slot, reason, status, notes);
    }

    @Transactional
    public void delete(int id,HospitalPrincipal user) {
        lock(id,user);
        appointments.delete(id);
    }
}
