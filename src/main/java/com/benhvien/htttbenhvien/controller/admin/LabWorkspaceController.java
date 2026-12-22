package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.LabResultRequest;
import com.benhvien.htttbenhvien.service.LabWorkspaceService;
import com.benhvien.htttbenhvien.service.ResultImageLinks;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.HttpStatus;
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
    private final LabWorkspaceService lab;

    public LabWorkspaceController(LabWorkspaceService lab) { this.lab = lab; }

    @GetMapping({"","/Index"})
    String index(Model model) {
        var board = lab.dashboard();
        model.addAttribute("pendingRequests", board.pending());
        model.addAttribute("pendingCount", board.pending().size());
        model.addAttribute("inProgressRequests", board.active());
        model.addAttribute("inProgressCount", board.active().size());
        model.addAttribute("completedRequests", board.completed());
        model.addAttribute("totalCompletedCount", board.completedCount());
        model.addAttribute("completedTodayCount", board.completedToday());
        model.addAttribute("totalRequestsToday", board.totalToday());
        model.addAttribute("serviceNames", board.statistics().stream().map(s -> s.name()).toList());
        model.addAttribute("serviceCounts", board.statistics().stream().map(s -> s.amount()).toList());
        return "Areas/Admin/LabWorkspace/Index";
    }

    @PostMapping("/AcceptRequest")
    String accept(@RequestParam int rsId,RedirectAttributes flash) {
        var error = lab.accept(rsId);
        if (error.isPresent()) flash.addFlashAttribute("error", error.get());
        else flash.addFlashAttribute("success","Đã nhận phiếu #"+rsId+". Bắt đầu thực hiện xét nghiệm/siêu âm!");
        return BACK;
    }

    @PostMapping({"/SubmitResult","/UpdateResult"})
    String result(@RequestParam int rsId,@RequestParam String resultValue,@RequestParam(defaultValue="") String resultImages,
                  @RequestParam(value="imageFiles",required=false) List<MultipartFile> imageFiles,
                  HttpServletRequest request,RedirectAttributes flash) {
        boolean update = request.getRequestURI().endsWith("/UpdateResult");
        var error = lab.submit(new LabResultRequest(rsId, resultValue, resultImages, update), imageFiles);
        if (error.isPresent()) flash.addFlashAttribute("error", error.get());
        else flash.addFlashAttribute("success",(update?"Đã cập nhật kết quả & hình ảnh cho phiếu #":"Đã trả kết quả cho phiếu #")+rsId+" thành công!");
        return BACK;
    }

    @GetMapping({"/PrintResult","/PrintResult/{requestId}"})
    String print(@PathVariable(required=false) Integer requestId,@RequestParam(required=false) Integer id,Model model) {
        if(id==null && requestId==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var row = lab.print(requestId == null ? id : requestId);
        model.addAttribute("row",row);
        model.addAttribute("imageLinks",ResultImageLinks.read((String)row.get("ResultImages")));
        return "Areas/Admin/LabWorkspace/PrintResult";
    }
}
