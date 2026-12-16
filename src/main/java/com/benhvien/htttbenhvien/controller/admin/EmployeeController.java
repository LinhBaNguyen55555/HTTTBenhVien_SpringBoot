package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.catalog.CatalogStore;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/Admin/Employee")
public class EmployeeController extends CatalogCrudController {
    private final JdbcClient db;

    public EmployeeController(CatalogStore store, JdbcClient db) {
        super(Catalog.EMPLOYEE,store,"Employee");
        this.db=db;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,Model model) {
        var rows=db.sql("""
            SELECT e.EmpID,e.FullName,e.AvatarUrl,e.Gender,e.AcademicTitle,e.JobTitle,e.Specialty,e.Phone,e.Email,d.DeptName,
                   COUNT(CASE WHEN e.JobTitle=N'Bác sĩ' THEN 1 END) OVER() doctorCount,
                   COUNT(CASE WHEN e.JobTitle IN (N'Y tá',N'Điều dưỡng') THEN 1 END) OVER() nurseCount
            FROM dbo.Employees e LEFT JOIN dbo.Departments d ON d.DeptID=e.DeptID
            WHERE :q='' OR CHARINDEX(:q,e.FullName)>0 OR CHARINDEX(:q,e.JobTitle)>0 ORDER BY e.EmpID
            """).param("q",searchString).query().listOfRows();
        model.addAttribute("rows",rows);
        model.addAttribute("doctorCount",rows.isEmpty()?0:rows.getFirst().get("doctorCount"));
        model.addAttribute("nurseCount",rows.isEmpty()?0:rows.getFirst().get("nurseCount"));
        model.addAttribute("searchString",searchString);
        return view("Index");
    }
}
