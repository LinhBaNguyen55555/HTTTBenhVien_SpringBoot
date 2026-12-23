package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.BookingDetails;
import com.benhvien.htttbenhvien.dto.request.BookingRequest;
import com.benhvien.htttbenhvien.dto.response.BookingPage;
import com.benhvien.htttbenhvien.repository.PatientBookingRepository;
import com.benhvien.htttbenhvien.validation.InputRules;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PatientBookingService {
    private final PatientBookingRepository bookings;
    private final AppointmentAvailability availability;

    public PatientBookingService(PatientBookingRepository bookings, AppointmentAvailability availability) {
        this.bookings = bookings;
        this.availability = availability;
    }

    @Transactional(readOnly = true)
    public List<AppointmentAvailability.TimeOption> slots(int doctor, LocalDate date) {
        return bookings.isDoctor(doctor) ? availability.options(doctor, date) : List.of();
    }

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
        if (slot == null || slot.isBlank())
            throw new IllegalArgumentException("Vui lòng chọn khung giờ khám còn hiệu lực.");
        int doctor = Integer.parseInt(request.doctorId());
        var valid = bookings.lockDoctor(doctor);
        if (valid.isEmpty()) throw new IllegalArgumentException("Vui lòng chọn bác sĩ.");
        boolean self = "self".equals(request.bookingType());
        if (!self && !"relative".equals(request.bookingType()))
            throw new IllegalArgumentException("Loại đặt lịch không hợp lệ.");
        Integer target = null;
        if (self) target = owner;
        else if (!request.selectedRelativeId().isBlank()) {
            target = bookings.lockRelative(owner, Integer.parseInt(request.selectedRelativeId()))
                    .orElseThrow(() -> new IllegalArgumentException("Hồ sơ người thân không thuộc tài khoản này."));
        }
        Integer schedule = availability.online(doctor, day, slot, request.scheduleId().strip(), target);
        var details = patientDetails(request.patient());
        int patient;
        if (self) {
            if (!details.empty()) bookings.updateOwner(owner, details);
            patient = owner;
        } else {
            patient = relative(owner, request, target, details);
        }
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
        String email = InputRules.optionalEmail(input.email());
        String dob = input.dob().strip();
        LocalDate date;
        try {
            date = dob.isEmpty() ? null : InputRules.birthDate(LocalDate.parse(dob));
        } catch (java.time.format.DateTimeParseException ex) {
            throw new IllegalArgumentException("Vui lòng nhập ngày sinh hợp lệ.");
        }
        String gender = input.gender();
        if (gender != null && !"true".equals(gender) && !"false".equals(gender))
            throw new IllegalArgumentException("Vui lòng chọn giới tính.");
        return new BookingDetails(citizen, insurance, address, occupation, workplace, email, date,
                gender == null ? null : Boolean.valueOf(gender));
    }

    private int relative(int owner, BookingRequest request, Integer id, BookingDetails details) {
        String name = field(request.patient().fullName(), 100);
        String phone = field(request.patient().phone(), 15);
        if (name == null || phone == null)
            throw new IllegalArgumentException("Vui lòng nhập họ tên và số điện thoại người thân.");
        phone = InputRules.phone(phone);
        if (id != null) {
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
