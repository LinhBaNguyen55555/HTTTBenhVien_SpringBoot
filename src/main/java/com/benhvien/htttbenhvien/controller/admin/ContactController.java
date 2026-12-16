package com.benhvien.htttbenhvien.controller.admin;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller("adminContactController")
@RequestMapping("/Admin/Contact")
public class ContactController {
    private final JdbcClient db;
    private static final String SELECT = """
            SELECT c.*,e.FullName resolvedName,FORMAT(c.SubmitDate,'dd/MM/yy HH:mm') shortDate,
            FORMAT(c.SubmitDate,'dd/MM/yyyy HH:mm') fullDate, FORMAT(c.ResolvedDate,'dd/MM/yyyy HH:mm') resolutionDate
            FROM dbo.Contacts c LEFT JOIN dbo.Employees e ON e.EmpID=c.ResolvedBy
            """;

    public ContactController(JdbcClient db) { this.db=db; }

    @GetMapping({"","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,@RequestParam(defaultValue="") String statusFilter,Model model) {
        var contacts=db.sql(SELECT+"""
                WHERE (:search='' OR CHARINDEX(:search,c.FullName)>0 OR CHARINDEX(:search,c.Subject)>0 OR
                CHARINDEX(:search,c.Email)>0 OR CHARINDEX(:search,c.Phone)>0) AND (:status='' OR c.Status=:status)
                ORDER BY c.SubmitDate DESC,c.ContactID DESC
                """).param("search",searchString).param("status",statusFilter).query().listOfRows();
        model.addAttribute("contacts",contacts);
        model.addAttribute("unresolved",contacts.stream().filter(c->c.get("Status")==null || "ChuaXuLy".equals(c.get("Status"))).count());
        model.addAttribute("resolved",contacts.stream().filter(c->"DaXuLy".equals(c.get("Status"))).count());
        model.addAttribute("searchString",searchString);
        model.addAttribute("statusFilter",statusFilter);
        return "Areas/Admin/Contact/Index";
    }

    private void contact(Integer id,Model model) {
        if(id==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var rows=db.sql(SELECT+" WHERE c.ContactID=?").param(id).query().listOfRows();
        if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        model.addAttribute("contact",rows.getFirst());
    }

    @GetMapping({"/Details","/Details/{contactId}"})
    String details(@PathVariable(required=false) Integer contactId,@RequestParam(required=false) Integer id,Model model) {
        contact(contactId==null?id:contactId,model);
        model.addAttribute("employees",db.sql("SELECT EmpID,FullName FROM dbo.Employees ORDER BY FullName").query().listOfRows());
        return "Areas/Admin/Contact/Details";
    }

    @PostMapping("/Resolve")
    String resolve(@RequestParam("ContactId") int id,@RequestParam("Status") String status,
                   @RequestParam(name="ResolvedBy",required=false) Integer employee,@RequestParam(name="ResolveNote",required=false) String note,
                   RedirectAttributes flash) {
        if(!Set.of("ChuaXuLy","DangXuLy","DaXuLy").contains(status)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if(employee!=null && db.sql("SELECT COUNT(*) FROM dbo.Employees WHERE EmpID=?").param(employee).query(Integer.class).single()==0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        int changed=db.sql("""
                UPDATE dbo.Contacts SET Status=:status,ResolvedBy=:employee,ResolveNote=:note,
                ResolvedDate=CASE WHEN :status='DaXuLy' THEN COALESCE(ResolvedDate,GETDATE()) ELSE ResolvedDate END WHERE ContactID=:id
                """).param("status",status).param("employee",employee,java.sql.Types.INTEGER).param("note",note,java.sql.Types.NVARCHAR).param("id",id).update();
        if(changed==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        flash.addFlashAttribute("success","Cập nhật trạng thái liên hệ thành công!");
        return "redirect:/Admin/Contact/Details/"+id;
    }

    @GetMapping({"/Delete","/Delete/{contactId}"})
    String confirm(@PathVariable(required=false) Integer contactId,@RequestParam(required=false) Integer id,Model model) {
        contact(contactId==null?id:contactId,model);
        return "Areas/Admin/Contact/Delete";
    }

    @PostMapping({"/Delete","/Delete/{contactId}"})
    String delete(@PathVariable(required=false) Integer contactId,@RequestParam(required=false) Integer id, RedirectAttributes flash) {
        if(contactId == null && id == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if(db.sql("DELETE FROM dbo.Contacts WHERE ContactID=?").param(contactId==null?id:contactId).update()>0)
            flash.addFlashAttribute("success","Xóa liên hệ thành công!");
        return "redirect:/Admin/Contact/Index";
    }
}
