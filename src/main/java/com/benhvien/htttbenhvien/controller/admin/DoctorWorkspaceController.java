package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.ClinicalOrderRequest;
import com.benhvien.htttbenhvien.dto.request.ClinicalPrescription;
import com.benhvien.htttbenhvien.dto.request.MedicalRecordRequest;
import com.benhvien.htttbenhvien.security.*;
import com.benhvien.htttbenhvien.service.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/DoctorWorkspace")
public class DoctorWorkspaceController {
    private static final String VIEWS="Areas/Admin/DoctorWorkspace/";
    private static final String BACK="redirect:/Admin/DoctorWorkspace/";
    private final DoctorVisitService visits;
    private final DoctorBilling billing;

    private final VnPayService vnPay;
    public DoctorWorkspaceController(DoctorVisitService visits,DoctorBilling billing,VnPayService vnPay) {this.visits=visits;this.billing=billing;this.vnPay=vnPay;}
    @GetMapping("/GenerateVnpayQrCode") @ResponseBody
    Map<String,Object> qr(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam int invoiceId,HttpServletRequest request) {
        return vnPay.doctorQr(user.employeeId(),invoiceId,request.getRemoteAddr());
    }
    @GetMapping({"","/Index"})
    String index(@AuthenticationPrincipal HospitalPrincipal user,Model model) {
        var board = user.role() == Workspace.ADMIN ? visits.overview() : visits.queue(user.employeeId());
        model.addAttribute("queue", board.queue());
        model.addAttribute("waitingLab", board.waitingLab());
        model.addAttribute("completedLab", board.completedLab());
        model.addAttribute("totalPatients", board.queue().size());
        model.addAttribute("waiting", board.waiting());
        model.addAttribute("waitingLabCount", board.waitingLab().size());
        model.addAttribute("completedLabCount", board.completedLab().size());
        return VIEWS+"Index";
    }
    @GetMapping("/Examine")
    String examine(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam(required=false) Integer appId,
                   @RequestParam(required=false) Integer recordId,Model model) {
        int id=visits.open(user.employeeId(),recordId,appId);
        model.addAllAttributes(visits.view(user.employeeId(),id,false,true));
        return VIEWS+"Examine";
    }
    @GetMapping({"/PrintRequisition","/PrintAdmissionSlip"})
    String print(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam int recordId, HttpServletRequest request,Model model) {
        model.addAllAttributes(visits.view(user.employeeId(),recordId,user.role()==Workspace.ADMIN,false));
        return VIEWS+(request.getRequestURI().endsWith("/PrintRequisition")?"PrintRequisition":"PrintAdmissionSlip");
    }
    private String back(int id,RedirectAttributes flash,String notice) {
        flash.addFlashAttribute("success",notice);
        return BACK+"Examine?recordId="+id;
    }
    @PostMapping("/UpdatePatientHistory")
    String history(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam("RecordId") int record,@RequestParam("PatientId") int patient,
                   @RequestParam(defaultValue="",name="PersonalMedicalHistory") String personal,@RequestParam(defaultValue="",name="FamilyMedicalHistory") String family,RedirectAttributes flash) {
        visits.history(user.employeeId(),record,patient,personal,family);
        return back(record,flash,"Đã cập nhật tiền sử bệnh thành công!");
    }
    @PostMapping("/SaveRecord")
    String save(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam("RecordId") int record,@RequestParam Map<String,String> values,RedirectAttributes flash) {
        billing.saveRecord(user.employeeId(), record, MedicalRecordRequest.from(values));
        return back(record,flash,"Nhập viện".equals(values.get("RecordType"))?"Đã gửi yêu cầu nhập viện thành công!":"Đã cập nhật bệnh án thành công!");
    }
    @PostMapping({"/AddPrescription","/EditPrescription"})
    String prescription(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam("RecordId") int record,@RequestParam(name="PrescriptionId",required=false) Integer rx,
                        @RequestParam("MedicineIds[]") List<Integer> meds,@RequestParam("Quantities[]") List<Integer> qty,@RequestParam("Dosages[]") List<String> doses,
                        HttpServletRequest request,RedirectAttributes flash) {
        boolean edit=request.getRequestURI().endsWith("/EditPrescription");
        if(edit && rx==null) throw DoctorVisitService.missing();
        billing.prescription(user.employeeId(),record, new ClinicalPrescription(edit ? rx : null, meds, qty, doses, false));
        return back(record,flash,edit?"Cập nhật đơn thuốc thành công!":"Thêm đơn thuốc thành công!");
    }
    @PostMapping("/DeletePrescription")
    String deleteRx(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam int recordId,@RequestParam int id,RedirectAttributes flash) {
        billing.prescription(user.employeeId(),recordId, ClinicalPrescription.removal(id));
        return back(recordId,flash,"Xóa đơn thuốc thành công!");
    }
    @PostMapping("/AddRecordService")
    String order(@AuthenticationPrincipal HospitalPrincipal user, @RequestParam("RecordId") int record,
                 @RequestParam(name="ServiceId", required=false) List<Integer> services,
                 @RequestParam Map<String,String> form, RedirectAttributes flash) {
        if (services == null || services.isEmpty() || services.contains(null))
            throw new IllegalArgumentException("Vui lòng chọn ít nhất một dịch vụ.");
        var orders = services.stream().map(id -> new ClinicalOrderRequest(id,
                form.getOrDefault("Note_" + id, form.getOrDefault("Note", "")))).toList();
        billing.addServices(user.employeeId(), record, orders);
        return back(record, flash, "Đã thêm " + orders.size() + " chỉ định dịch vụ.");
    }
    @PostMapping("/EditRecordService")
    String edit(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam int recordId,@RequestParam int rsId,@RequestParam("ServiceId") int service,
                @RequestParam(name="Note",defaultValue="") String note,RedirectAttributes flash) {
        billing.service(user.employeeId(),recordId,rsId,service,note);
        return back(recordId,flash,"Đã cập nhật chỉ định cận lâm sàng thành công!");
    }
    @PostMapping("/DeleteRecordService")
    String remove(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam int recordId,@RequestParam int rsId,RedirectAttributes flash) {
        billing.service(user.employeeId(),recordId,rsId,null,null);
        return back(recordId,flash,"Đã xóa chỉ định cận lâm sàng thành công!");
    }
    @PostMapping({"/ConfirmRecordServices","/UnlockRecordServices"})
    String seal(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam("RecordId") int record,HttpServletRequest request,RedirectAttributes flash) {
        boolean close=request.getRequestURI().endsWith("/ConfirmRecordServices");
        billing.seal(user.employeeId(),record,close);
        return back(record,flash,close?"Đã chốt chỉ định và gửi hóa đơn sang quầy thu ngân.":"Đã mở khóa chỉ định thành công!");
    }
    @PostMapping("/CancelAppointment")
    String cancel(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam int id,@RequestParam(defaultValue="Bác sĩ hủy lịch do trễ hẹn") String reason,RedirectAttributes flash) {
        visits.cancel(user.employeeId(),id,reason,user.role()==Workspace.ADMIN);
        flash.addFlashAttribute("success","Đã hủy lịch hẹn của bệnh nhân do trễ hẹn thành công!");
        return BACK+"Index";
    }
    @GetMapping("/CheckPaymentStatus") @ResponseBody
    Map<String,Object> payment(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam int invoiceId) {
        return billing.payment(user.employeeId(),invoiceId,false);
    }
    @PostMapping("/ConfirmBankTransferPayment") @ResponseBody
    Map<String,Object> confirm(@AuthenticationPrincipal HospitalPrincipal user,@RequestParam int invoiceId) {
        return billing.payment(user.employeeId(),invoiceId,true);
    }
    @ExceptionHandler({IllegalArgumentException.class,DataIntegrityViolationException.class})
    String error(RuntimeException ex,HttpServletRequest request,RedirectAttributes flash) {
        flash.addFlashAttribute("error",ex instanceof IllegalArgumentException?ex.getMessage():"Dữ liệu nhập không phù hợp với hồ sơ. Vui lòng kiểm tra lại.");
        String id=Objects.toString(request.getParameter("RecordId"),request.getParameter("recordId"));
        return BACK+(id!=null && id.matches("[1-9][0-9]{0,9}")?"Examine?recordId="+id:"Index");
    }
}
