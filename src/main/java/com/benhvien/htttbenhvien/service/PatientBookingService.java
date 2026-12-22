package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.BookingDetails;
import com.benhvien.htttbenhvien.dto.request.BookingRequest;
import com.benhvien.htttbenhvien.dto.response.BookingPage;
import com.benhvien.htttbenhvien.repository.PatientBookingRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PatientBookingService {
    private static final List<String> SLOTS = List.of("07:00","08:00","09:00","10:00","11:00","13:00","14:00","15:00","16:00");
    private final PatientBookingRepository bookings;
    public PatientBookingService(PatientBookingRepository bookings) { this.bookings = bookings; }

    public BookingPage page(int owner, Integer department, Integer doctorId) {
        var patient = bookings.patient(owner);
        var relatives = bookings.relatives(owner);
        var doctors = bookings.doctors();
        var departments = bookings.departments();
        Integer selected = doctorId == null ? department : doctors.stream()
                .filter(d -> doctorId.equals(d.EmpID())).map(BookingPage.Doctor::DeptID)
                .findFirst().orElse(department);
        return new BookingPage(patient, relatives, doctors, departments, selected, doctorId);
    }

    @Transactional
    public void book(int owner, Map<String,String> form) {
        book(owner, BookingRequest.from(form));
    }

    @Transactional
    public void book(int owner, BookingRequest request) {
        LocalDate day = LocalDate.parse(request.appDate());
        String slot = request.timeSlot();
        if (slot == null || !SLOTS.contains(slot) || !day.atTime(LocalTime.parse(slot)).isAfter(LocalDateTime.now()))
            throw new IllegalArgumentException("Vui lòng chọn khung giờ khám còn hiệu lực.");
        int doctor = Integer.parseInt(request.doctorId());
        var valid = bookings.lockDoctor(doctor);
        if (valid.isEmpty()) throw new IllegalArgumentException("Vui lòng chọn bác sĩ.");
        int taken = bookings.countSlot(doctor, day, slot, AppointmentService.CANCELLED);
        if (taken>=15) throw new IllegalArgumentException("Khung giờ đã đủ 15 người, vui lòng chọn giờ khác.");
        String postedSchedule=request.scheduleId().strip();
        Integer schedule=null;
        if (!postedSchedule.isEmpty()) {
            schedule=bookings.availableSchedule(postedSchedule, doctor, day)
                       .orElseThrow(()->new IllegalArgumentException("Ca trực đã thay đổi, vui lòng chọn lại."));
        }
        int patient = switch (request.bookingType()) {
            case "self" -> {
                var details = patientDetails(request.patient());
                if (!details.empty()) bookings.updateOwner(owner, details);
                yield owner;
            }
            case "relative" -> relative(owner, request);
            default -> throw new IllegalArgumentException("Loại đặt lịch không hợp lệ.");
        };
        bookings.insert(patient, doctor, day, slot, request.reason(), schedule);
    }

    private static String field(String raw, int limit) {
        String value = raw == null ? "" : raw.strip();
        if (value.length() > limit) throw new IllegalArgumentException("Thông tin bệnh nhân vượt quá độ dài cho phép.");
        return value.isEmpty() ? null : value;
    }

    private static BookingDetails patientDetails(BookingRequest.PatientInput input) {
        String citizen = field(input.citizenId(), 20);
        String insurance = field(input.bhytCode(), 20);
        String address = field(input.address(), 255);
        String occupation = field(input.occupation(), 200);
        String workplace = field(input.workplaceOrSchool(), 500);
        String email = field(input.email(), 100);
        if (email != null && !email.matches("[^@\\s]+@[^@\\s]+"))
            throw new IllegalArgumentException("Vui lòng nhập email hợp lệ.");
        String dob = input.dob().strip();
        LocalDate date;
        try {
            date = dob.isEmpty() ? null : LocalDate.parse(dob);
            if (date != null && date.isAfter(LocalDate.now()))
                throw new IllegalArgumentException("Ngày sinh không được sau ngày hiện tại.");
        } catch (java.time.format.DateTimeParseException ex) {
            throw new IllegalArgumentException("Vui lòng nhập ngày sinh hợp lệ.");
        }
        String gender = input.gender();
        if (gender != null && !"true".equals(gender) && !"false".equals(gender))
            throw new IllegalArgumentException("Vui lòng chọn giới tính.");
        return new BookingDetails(citizen, insurance, address, occupation, workplace, email, date,
                gender == null ? null : Boolean.valueOf(gender));
    }

    private int relative(int owner, BookingRequest request) {
        var details = patientDetails(request.patient());
        String name = field(request.patient().fullName(), 100);
        String phone = field(request.patient().phone(), 15);
        if (name == null || phone == null)
            throw new IllegalArgumentException("Vui lòng nhập họ tên và số điện thoại người thân.");
        if (!request.selectedRelativeId().isBlank()) {
            int id = bookings.lockRelative(owner, Integer.parseInt(request.selectedRelativeId()))
                    .orElseThrow(() -> new IllegalArgumentException("Hồ sơ người thân không thuộc tài khoản này."));
            bookings.updateRelative(owner, id, name, phone, details);
            return id;
        }
        if (details.dob() == null) throw new IllegalArgumentException("Vui lòng nhập ngày sinh của người thân.");
        // Số liên hệ có thể dùng chung. Không tự chọn hồ sơ để ghi đè khi thêm người thân.
        if (bookings.duplicateRelative(owner, name, phone, details))
            throw new IllegalArgumentException("Thông tin trùng hồ sơ đã lưu. Vui lòng chọn đúng người thân trong danh sách.");
        String code = "BN" + UUID.randomUUID().toString().replace("-", "");
        return bookings.insertRelative(owner, name, phone, details, code);
    }
}
