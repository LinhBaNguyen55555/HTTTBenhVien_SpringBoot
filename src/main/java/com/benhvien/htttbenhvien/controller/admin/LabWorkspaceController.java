package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.service.DoctorBilling;
import com.benhvien.htttbenhvien.service.LabImageStorage;
import com.benhvien.htttbenhvien.service.ResultImageLinks;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/Admin/LabWorkspace")
public class LabWorkspaceController {
    private static final String BACK = "redirect:/Admin/LabWorkspace/Index";
    private static final String PENDING = "(COALESCE(rs.Status,'') IN ('','ChoThucHien',N'Chờ thực hiện','Pending','New',N'Mới'))";
    private static final String ACTIVE = "rs.Status IN ('DangThucHien',N'Đang thực hiện','InProgress','Processing')";
    private static final String DONE = "rs.Status IN ('HoanThanh',N'Hoàn thành','Completed','Done','DaCoKetQua',N'Đã có kết quả')";
    private static final String PAID = """
            (r.IsEmergency=1 OR EXISTS(SELECT 1 FROM dbo.InvoiceDetails d JOIN dbo.Invoices i ON i.InvoiceID=d.InvoiceID
             WHERE i.RecordID=r.RecordID AND d.ItemID=rs.ServiceID AND d.ItemType=N'Dịch vụ' AND i.Status IN (:paidStatuses)))
            """;
    private static final String SELECT = """
            SELECT rs.RS_ID id,rs.RecordID,rs.ResultValue,rs.ResultImages,rs.Status,FORMAT(rs.ExecuteDate,'dd/MM/yyyy HH:mm') date,
                   FORMAT(COALESCE(rs.ExecuteDate,GETDATE()),'dd/MM/yyyy HH:mm') printDate,
                   CASE WHEN CAST(rs.ExecuteDate AS date)=CAST(GETDATE() AS date) THEN 1 ELSE 0 END today,
                   p.FullName patient,p.PatientCode,p.Phone,s.ServiceName service,s.Description description,e.FullName doctor,
                   CAST(COALESCE(r.IsEmergency,0) AS bit) emergency,
            """+"CASE WHEN "+PAID+" THEN 1 ELSE 0 END paid, CASE WHEN "+PENDING+" THEN 'pending' WHEN "+ACTIVE+
            " THEN 'active' WHEN "+DONE+" THEN 'done' ELSE 'other' END state "+
            "FROM dbo.RecordServices rs JOIN dbo.MedicalRecords r ON r.RecordID=rs.RecordID JOIN dbo.Patients p ON p.PatientID=r.PatientID "+
            "JOIN dbo.MedicalServices s ON s.ServiceID=rs.ServiceID LEFT JOIN dbo.Employees e ON e.EmpID=rs.DoctorID ";
    private final JdbcClient db;
    private final LabImageStorage images;
    public LabWorkspaceController(JdbcClient db, LabImageStorage images) {this.db=db;this.images=images;}

    @GetMapping({"","/Index"})
    String index(Model model) {
        var rows=db.sql(SELECT+" ORDER BY rs.RS_ID DESC")
                .param("paidStatuses", DoctorBilling.PAID).query().listOfRows();
        rows.forEach(r->r.put("imageLinks",ResultImageLinks.read((String)r.get("ResultImages"))));
        var pending=rows.stream().filter(r->"pending".equals(r.get("state"))).toList();
        var active=rows.stream().filter(r->"active".equals(r.get("state"))).toList();
        var done=rows.stream().filter(r->"done".equals(r.get("state"))).toList();
        model.addAttribute("pendingRequests",pending); model.addAttribute("pendingCount",pending.size());
        model.addAttribute("inProgressRequests",active); model.addAttribute("inProgressCount",active.size());
        model.addAttribute("completedRequests",done.stream().limit(30).toList());
        model.addAttribute("totalCompletedCount",done.size());
        model.addAttribute("completedTodayCount",done.stream().filter(r->Integer.valueOf(1).equals(r.get("today"))).count());
        model.addAttribute("totalRequestsToday",rows.stream().filter(r->Integer.valueOf(1).equals(r.get("today"))).count());
        var stats=db.sql("""
                SELECT TOP(5) s.ServiceName name,COUNT(*) amount FROM dbo.RecordServices rs JOIN dbo.MedicalServices s ON s.ServiceID=rs.ServiceID
                GROUP BY s.ServiceName ORDER BY COUNT(*) DESC,s.ServiceName
                """).query().listOfRows();
        model.addAttribute("serviceNames",stats.stream().map(s->s.get("name")).toList());
        model.addAttribute("serviceCounts",stats.stream().map(s->s.get("amount")).toList());
        return "Areas/Admin/LabWorkspace/Index";
    }

    @PostMapping("/AcceptRequest")
    String accept(@RequestParam int rsId,RedirectAttributes flash) {
        int count=db.sql("UPDATE rs SET Status='DangThucHien',ExecuteDate=GETDATE() FROM dbo.RecordServices rs JOIN dbo.MedicalRecords r ON r.RecordID=rs.RecordID WHERE RS_ID=:id AND "+PENDING+" AND "+PAID)
                .param("id",rsId).param("paidStatuses",DoctorBilling.PAID).update();
        if (count == 0) {
            var pending = db.sql("SELECT CASE WHEN "+PENDING+" THEN 1 ELSE 0 END FROM dbo.RecordServices rs WHERE rs.RS_ID=?")
                    .param(rsId).query(Integer.class).optional();
            String message = pending.map(value -> value == 1
                    ? "Dịch vụ cận lâm sàng này chưa được thanh toán! Bệnh nhân cần đóng phí trước khi thực hiện."
                    : "Phiếu không còn chờ thực hiện.").orElse("Không tìm thấy phiếu yêu cầu.");
            flash.addFlashAttribute("error", message);
        }
        else flash.addFlashAttribute("success","Đã nhận phiếu #"+rsId+". Bắt đầu thực hiện xét nghiệm/siêu âm!");
        return BACK;
    }

    @PostMapping({"/SubmitResult","/UpdateResult"})
    String result(@RequestParam int rsId,@RequestParam String resultValue,@RequestParam(defaultValue="") String resultImages,
                  @RequestParam(value="imageFiles",required=false) List<MultipartFile> imageFiles,
                  HttpServletRequest request,RedirectAttributes flash) {
        if(resultValue.isBlank()) {
            flash.addFlashAttribute("error","Vui lòng nhập kết quả thực hiện.");
            return BACK;
        }
        List<String> combined=new ArrayList<>();
        if (!resultImages.isBlank()) {
            var parsed=ResultImageLinks.read(resultImages);
            if (parsed.isEmpty()) {
                flash.addFlashAttribute("error","Đường dẫn hình ảnh kết quả không hợp lệ.");
                return BACK;
            }
            combined.addAll(parsed);
        }
        if (imageFiles != null) {
            try {
                for (MultipartFile file : imageFiles) {
                    String saved=images.store(file);
                    if (saved != null) combined.add(saved);
                }
            } catch (IllegalArgumentException ex) {
                flash.addFlashAttribute("error",ex.getMessage());
                return BACK;
            }
        }
        boolean update=request.getRequestURI().endsWith("/UpdateResult");
        String stored=ResultImageLinks.format(combined);
        int count=db.sql("UPDATE rs SET ResultValue=?,ResultImages=?,Status='HoanThanh',ExecuteDate=GETDATE() FROM dbo.RecordServices rs WHERE RS_ID=? AND "+(update?DONE:ACTIVE))
                .param(resultValue.strip()).param(stored).param(rsId).update();
        if(count==0) flash.addFlashAttribute("error",update?"Chỉ có thể cập nhật phiếu đã hoàn thành.":"Phiếu không ở trạng thái đang thực hiện.");
        else flash.addFlashAttribute("success",(update?"Đã cập nhật kết quả & hình ảnh cho phiếu #":"Đã trả kết quả cho phiếu #")+rsId+" thành công!");
        return BACK;
    }

    @GetMapping({"/PrintResult","/PrintResult/{requestId}"})
    String print(@PathVariable(required=false) Integer requestId,@RequestParam(required=false) Integer id,Model model) {
        if(id==null && requestId==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var rows=db.sql(SELECT+" WHERE rs.RS_ID=:id")
                .param("id",requestId==null?id:requestId).param("paidStatuses",DoctorBilling.PAID).query().listOfRows();
        if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var row=rows.getFirst();
        model.addAttribute("row",row);
        model.addAttribute("imageLinks",ResultImageLinks.read((String)row.get("ResultImages")));
        return "Areas/Admin/LabWorkspace/PrintResult";
    }
}
