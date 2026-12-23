package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.response.DoctorQueue;
import com.benhvien.htttbenhvien.repository.DoctorVisitRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class DoctorVisitService {
    private static final Set<String> ARRIVED = Set.of("CheckedIn","Đã tiếp nhận","Completed","Hoàn thành");
    private final DoctorVisitRepository repository;
    private final PrescriptionPayments payments;
    public DoctorVisitService(DoctorVisitRepository repository,PrescriptionPayments payments) { this.repository=repository; this.payments=payments; }

    public DoctorQueue queue(int doctor) {
        var now=LocalDateTime.now();
        var today=now.toLocalDate();
        repository.expire(doctor, now.getHour() >= 21 ? today.plusDays(1) : today);
        return readQueue(doctor, now);
    }

    @Transactional(readOnly = true)
    public DoctorQueue overview() {
        return readQueue(null, LocalDateTime.now());
    }

    private DoctorQueue readQueue(Integer doctor, LocalDateTime now) {
        var today = now.toLocalDate();
        var rows=repository.queue(doctor, today, now, ARRIVED, AppointmentService.PENDING, AppointmentService.CANCELLED);
        var tracking=repository.labFollowUp(doctor, today);
        var waitingLab = tracking.stream().filter(r -> r.done() == 0).toList();
        var complete = tracking.stream().filter(r -> r.done() == 1).toList();
        return new DoctorQueue(rows, waitingLab, complete,
                rows.stream().filter(r -> Boolean.FALSE.equals(r.IsExamined())).count());
    }

    public int open(int doctor,Integer recordId,Integer appId) {
        if(recordId!=null && recordId>0) { owned(doctor,recordId); return recordId; }
        if(appId==null) throw missing();
        var appointments=repository.lockAppointment(appId);
        if(appointments.isEmpty()) throw missing();
        var existing=repository.recordsForAppointment(appId);
        if(!existing.isEmpty()) {
            if(!Integer.valueOf(doctor).equals(existing.getFirst().get("DoctorID"))) throw missing();
            return (Integer)existing.getFirst().get("RecordID");
        }
        var a=appointments.getFirst();
        if(!Integer.valueOf(doctor).equals(a.get("DoctorID"))) throw missing();
        String appointmentStatus = Objects.toString(a.get("Status"),"");
        if (AppointmentService.CANCELLED.contains(appointmentStatus) || AppointmentService.PENDING.contains(appointmentStatus))
            throw new IllegalArgumentException("Lịch hẹn chưa sẵn sàng để khám.");
        return repository.openRecord(appId, doctor, (int) a.get("PatientID"), (String) a.get("Reason"));
    }

    public static ResponseStatusException missing() {return new ResponseStatusException(HttpStatus.NOT_FOUND);}

    Map<String,Object> owned(int doctor,int id) {
        var rows=repository.lockOwned(doctor, id);
        if(rows.isEmpty()) throw missing();
        return rows.getFirst();
    }

    private static Set<Integer> pendingServiceIds(List<Map<String,Object>> orders) {
        return orders.stream()
                .filter(row -> "Chờ thực hiện".equals(RecordServiceDirectory.state((String)row.get("Status"))))
                .map(row -> (Integer)row.get("ServiceId")).collect(Collectors.toSet());
    }

    Set<Integer> pendingServiceIds(int record) {
        return pendingServiceIds(repository.orders(record));
    }

    @Transactional(readOnly=true)
    public Map<String,Object> view(int doctor,int id,boolean allDoctors,boolean form) {
        var rows=repository.view(doctor, id, allDoctors);
        if(rows.isEmpty()) throw missing();
        var record=rows.getFirst();
        var orders=repository.orders(id);
        Map<String,Object> model=new HashMap<>();
        for (var order : orders) {
            order.put("displayStatus", RecordServiceDirectory.state((String) order.get("Status")));
            order.put("imageLinks", ResultImageLinks.read((String)order.get("ResultImages")));
        }
        model.put("r",record); model.put("orders",orders); model.put("today",LocalDate.now());
        model.put("serviceTotal",orders.stream().map(rs->(BigDecimal)rs.get("BasePrice")).reduce(BigDecimal.ZERO,BigDecimal::add));
        if(form) {
            model.put("icds",repository.activeCodes());
            model.put("medicines",repository.medicines());
            model.put("services",repository.services());
            model.put("pendingServiceIds",pendingServiceIds(orders));
            model.put("departments",repository.departments());
            var prescriptions=repository.prescriptions(id);
            model.put("prescriptions",prescriptions);
            var lines=repository.lines(id);
            var grouped=lines.stream().collect(Collectors.groupingBy(l->l.get("PrescriptionID")));
            model.put("lines",grouped);
            var json=new HashMap<Object,String>();
            var mapper=tools.jackson.databind.json.JsonMapper.builder().build();
            grouped.forEach((key,rowsForOrder)->json.put(key,mapper.writeValueAsString(rowsForOrder)));
            model.put("rxJson",json);
            String status=Objects.toString(record.get("InvoiceStatus"),"");
            model.put("draft",status.isEmpty()||status.equals("ChuaChot"));
            model.put("confirmed",DoctorBilling.UNPAID.contains(status));
            boolean paid=DoctorBilling.PAID.contains(status);
            model.put("paid",paid);
            boolean canPrescribe=Objects.equals(record.get("DoctorID"),doctor) && !"Huy".equals(status)
                    && (!paid || payments.enabled());
            model.put("canPrescribe",canPrescribe);
            Set<Integer> open=paid && canPrescribe ? payments.openPrescriptions((int)record.get("InvoiceID")) : Set.of();
            for(var rx:prescriptions) {
                rx.put("editable",canPrescribe && Objects.equals(rx.get("DoctorID"),doctor)
                        && DoctorBilling.PENDING_RX.contains(Objects.toString(rx.get("Status"),""))
                        && (!paid || open.contains(rx.get("PrescriptionID"))));
            }
        }
        return model;
    }

    public void history(int doctor,int id,int patient,String personal,String family) {
        if(!Integer.valueOf(patient).equals(owned(doctor,id).get("PatientID"))) throw missing();
        repository.updateHistory(patient, personal, family);
    }

    public void cancel(int doctor,int app,String reason,boolean admin) {
        if(repository.cancel(doctor, app, reason, admin, ARRIVED, AppointmentService.CANCELLED)==0)
            throw new IllegalArgumentException("Lịch hẹn không còn có thể hủy.");
    }
}
