package com.benhvien.htttbenhvien.controller.admin;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.transaction.annotation.Transactional;
import com.benhvien.htttbenhvien.security.HospitalAuthenticationProvider;
import com.benhvien.htttbenhvien.security.Workspace;
import java.util.Set;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.catalog.CatalogImages;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.benhvien.htttbenhvien.service.DoctorVisitService;

@Controller("adminAccountController")
@RequestMapping("/Admin/Account")
public class AccountController {
    private final JdbcClient db;
    private final CatalogImages images;

    public AccountController(JdbcClient db, CatalogImages images) {
        this.db = db;
        this.images = images;
    }

    @GetMapping("/AccessDenied")
    @ResponseStatus(org.springframework.http.HttpStatus.FORBIDDEN)
    String accessDenied() {
        return "error/403";
    }

    @GetMapping("/Profile")
    String profile(@AuthenticationPrincipal HospitalPrincipal user, Model model) {
        var row = db.sql("""
                SELECT e.FullName,e.Email,e.Phone,e.Gender,e.AvatarUrl,a.RoleName,d.DeptName
                FROM dbo.Accounts a JOIN dbo.Employees e ON e.EmpID=a.EmpID
                LEFT JOIN dbo.Departments d ON d.DeptID=e.DeptID WHERE a.AccountID=? AND e.EmpID=?
                """).param(user.accountId()).param(user.employeeId()).query().listOfRows().stream()
                .findFirst().orElseThrow(DoctorVisitService::missing);
        model.addAttribute("profile", row);
        String avatar = (String)row.get("AvatarUrl");
        model.addAttribute("avatar", "/assets/img/imagedoctor/" + (avatar == null || avatar.isBlank() ? "default-avatar.jpg" : avatar));
        return "Areas/Admin/Account/Profile";
    }

    @PostMapping("/Profile")
    @Transactional
    public String updateProfile(@AuthenticationPrincipal HospitalPrincipal user,
            @RequestParam("FullName") String name, @RequestParam(name="Phone",required=false) String phone,
            @RequestParam(name="Email",required=false) String email, @RequestParam(name="Gender",required=false) Boolean gender,
            @RequestParam(name="OldPassword",defaultValue="") String oldPassword,
            @RequestParam(name="NewPassword",defaultValue="") String newPassword,
            @RequestParam(name="ConfirmNewPassword",defaultValue="") String confirm,
            @RequestParam(name="AvatarFile",required=false) MultipartFile avatar, Model model, RedirectAttributes flash) {
        String current = db.sql("SELECT Password FROM dbo.Accounts WITH (UPDLOCK,HOLDLOCK) WHERE AccountID=? AND EmpID=?")
                .param(user.accountId()).param(user.employeeId()).query(String.class).optional().orElseThrow(DoctorVisitService::missing);
        boolean changePassword = !oldPassword.isEmpty() || !newPassword.isEmpty();
        String error = null;
        if (name.isBlank()) error = "Vui lòng nhập họ và tên.";
        else if (changePassword) {
            if (oldPassword.isEmpty() || newPassword.isEmpty()) error = "Vui lòng nhập cả mật khẩu cũ và mật khẩu mới để đổi mật khẩu.";
            else if (!HospitalAuthenticationProvider.matchesStaffPassword(oldPassword, current)) error = "Mật khẩu cũ không chính xác.";
            else if (!newPassword.equals(confirm)) error = "Mật khẩu xác nhận không khớp.";
        }
        String image = null;
        if (error == null && avatar != null && !avatar.isEmpty()) {
            try { image = images.saveEmployeeAvatar(avatar); }
            catch (IllegalArgumentException ex) { error = ex.getMessage(); }
        }
        if (error != null) {
            model.addAttribute("error", error);
            String view = profile(user, model);
            @SuppressWarnings("unchecked")
            var fields = new java.util.LinkedHashMap<>((java.util.Map<String,Object>)model.getAttribute("profile"));
            fields.put("FullName", name);
            fields.put("Phone", phone);
            fields.put("Email", email);
            fields.put("Gender", gender);
            model.addAttribute("profile",fields);
            return view;
        }
        db.sql("UPDATE dbo.Employees SET FullName=?,Phone=?,Email=?,Gender=?,AvatarUrl=COALESCE(?,AvatarUrl) WHERE EmpID=?")
                .param(name).param(phone).param(email).param(gender).param(image).param(user.employeeId()).update();
        if (changePassword) {
            db.sql("UPDATE dbo.Accounts SET Password=? WHERE AccountID=?").param(HospitalAuthenticationProvider.legacyStaffHash(newPassword))
                    .param(user.accountId()).update();
        }
        flash.addFlashAttribute("success",changePassword ? "Cập nhật thông tin và mật khẩu thành công!" : "Cập nhật thông tin thành công!");
        return "redirect:/Admin/Account/Profile";
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,@RequestParam(defaultValue="") String roleFilter,Model model){
        var rows=db.sql("""
            SELECT a.AccountID,a.Username,a.RoleName,a.IsActive,e.FullName,e.JobTitle,d.DeptName
            FROM dbo.Accounts a LEFT JOIN dbo.Employees e ON e.EmpID=a.EmpID LEFT JOIN dbo.Departments d ON d.DeptID=e.DeptID
            WHERE (:q='' OR CHARINDEX(:q,a.Username)>0 OR CHARINDEX(:q,e.FullName)>0) AND (:role='' OR a.RoleName=:role)
            ORDER BY a.AccountID DESC
            """).param("q",searchString).param("role",roleFilter).query().listOfRows();
        model.addAttribute("rows",rows);
        model.addAttribute("active",rows.stream().filter(r->Boolean.TRUE.equals(r.get("IsActive"))).count());
        model.addAttribute("locked",rows.stream().filter(r->Boolean.FALSE.equals(r.get("IsActive"))).count());
        model.addAttribute("admins",rows.stream().filter(r->"Admin".equals(r.get("RoleName"))).count());
        model.addAttribute("searchString",searchString);
        model.addAttribute("roleFilter",roleFilter);
        return "Areas/Admin/Account/Index";
    }
    @PostMapping({"/ToggleStatus","/ToggleStatus/{key}"})
    String toggle(@PathVariable(required=false) Integer key,@RequestParam(required=false) Integer id,RedirectAttributes flash){
        Integer account=key==null?id:key;
        if(account==null) throw DoctorVisitService.missing();
        boolean active=db.sql("UPDATE dbo.Accounts SET IsActive=CASE WHEN COALESCE(IsActive,1)=1 THEN 0 ELSE 1 END OUTPUT inserted.IsActive WHERE AccountID=?")
                .param(account).query(Boolean.class).optional().orElseThrow(DoctorVisitService::missing);
        flash.addFlashAttribute("success",active?"Đã mở khóa tài khoản!":"Đã khóa tài khoản!");
        return "redirect:/Admin/Account/Index";
    }

    private static final Set<String> FORM_ROLES = Set.of("Admin", "Doctor", "Nurse", "Receptionist");

    private String form(Integer id, Integer employee, String username, String role, boolean active, Model model) {
        var employees = db.sql("""
                SELECT e.EmpID, CONCAT(e.FullName, ' - ', COALESCE(e.JobTitle, 'N/A')) AS label
                FROM dbo.Employees e
                WHERE ? > 0 OR NOT EXISTS (SELECT 1 FROM dbo.Accounts a WHERE a.EmpID=e.EmpID)
                ORDER BY e.FullName, e.EmpID
                """).param(id == null ? 0 : id).query().listOfRows();
        model.addAttribute("accountId", id);
        model.addAttribute("employees", employees);
        model.addAttribute("empId", employee);
        model.addAttribute("username", username);
        model.addAttribute("role", role);
        model.addAttribute("extraRole", role != null && !role.isBlank() && !FORM_ROLES.contains(role) ? role : null);
        model.addAttribute("active", active);
        return "Areas/Admin/Account/" + (id == null ? "Create" : "Edit");
    }

    @GetMapping("/Create")
    String create(Model model) {
        return form(null, null, "", "", true, model);
    }

    @GetMapping("/Edit/{id}")
    String edit(@PathVariable int id, Model model) {
        var row = db.sql("SELECT EmpID, Username, RoleName, IsActive FROM dbo.Accounts WHERE AccountID=?")
                .param(id).query().listOfRows().stream().findFirst().orElseThrow(DoctorVisitService::missing);
        return form(id, (Integer) row.get("EmpID"), (String) row.get("Username"),
                (String) row.get("RoleName"), Boolean.TRUE.equals(row.get("IsActive")), model);
    }

    @Transactional
    @PostMapping({"/Create", "/Edit/{id}"})
    public String save(@PathVariable(required=false) Integer id,
            @RequestParam(name="AccountId", required=false) Integer postedId,
            @RequestParam(name="EmpId", required=false) Integer employee,
            @RequestParam(name="Username", defaultValue="") String username,
            @RequestParam(name="RoleName", defaultValue="") String role,
            @RequestParam(name="IsActive", defaultValue="false") boolean active,
            @RequestParam(name="Password", defaultValue="") String initialPassword,
            @RequestParam(name="NewPassword", defaultValue="") String newPassword,
            Model model, RedirectAttributes flash) {
        if (id != null && (!id.equals(postedId) || db.sql("SELECT COUNT(*) FROM dbo.Accounts WITH (UPDLOCK,HOLDLOCK) WHERE AccountID=?")
                .param(id).query(Integer.class).single() == 0)) throw DoctorVisitService.missing();
        String error = null;
        if (username.isBlank() || username.length() > 50) error = "Tên đăng nhập phải có từ 1 đến 50 ký tự.";
        else if (Workspace.fromStaffRole(role).isEmpty()) error = "Vui lòng chọn vai trò.";
        else if (id == null && initialPassword.isEmpty()) error = "Vui lòng nhập mật khẩu.";
        else if (employee == null || db.sql("SELECT COUNT(*) FROM dbo.Employees WITH (HOLDLOCK) WHERE EmpID=?")
                .param(employee).query(Integer.class).single() == 0) error = "Vui lòng chọn nhân viên.";
        else {
            int excluded = id == null ? -1 : id;
            if (db.sql("SELECT COUNT(*) FROM dbo.Accounts WITH (UPDLOCK,HOLDLOCK) WHERE Username=? AND AccountID<>?")
                    .param(username).param(excluded).query(Integer.class).single() > 0) error = "Tên đăng nhập đã tồn tại.";
            else if (db.sql("SELECT COUNT(*) FROM dbo.Accounts WITH (UPDLOCK,HOLDLOCK) WHERE EmpID=? AND AccountID<>?")
                    .param(employee).param(excluded).query(Integer.class).single() > 0) error = "Nhân viên đã có tài khoản.";
        }
        if (error != null) {
            model.addAttribute("error", error);
            return form(id, employee, username, role, active, model);
        }
        if (id == null) {
            db.sql("INSERT dbo.Accounts(EmpID,Username,RoleName,IsActive,Password) VALUES(?,?,?,?,?)")
                    .param(employee).param(username).param(role).param(active)
                    .param(HospitalAuthenticationProvider.legacyStaffHash(initialPassword)).update();
        } else {
            db.sql("UPDATE dbo.Accounts SET EmpID=?,Username=?,RoleName=?,IsActive=? WHERE AccountID=?")
                    .param(employee).param(username).param(role).param(active).param(id).update();
            if (!newPassword.isEmpty()) {
                db.sql("UPDATE dbo.Accounts SET Password=? WHERE AccountID=?")
                        .param(HospitalAuthenticationProvider.legacyStaffHash(newPassword)).param(id).update();
            }
        }
        flash.addFlashAttribute("success", id == null ? "Tạo tài khoản thành công!" : "Cập nhật tài khoản thành công!");
        return "redirect:/Admin/Account/Index";
    }

    @GetMapping("/Delete/{id}")
    String delete(@PathVariable int id, Model model) {
        var account = db.sql("""
                SELECT a.AccountID, a.Username, a.RoleName, a.IsActive, e.FullName
                FROM dbo.Accounts a LEFT JOIN dbo.Employees e ON e.EmpID = a.EmpID
                WHERE a.AccountID = ?
                """).param(id).query().listOfRows().stream().findFirst().orElseThrow(DoctorVisitService::missing);
        model.addAttribute("account", account);
        return "Areas/Admin/Account/Delete";
    }

    @PostMapping("/Delete/{id}")
    String confirmDelete(@PathVariable int id, RedirectAttributes flash) {
        if (db.sql("DELETE FROM dbo.Accounts WHERE AccountID = ?").param(id).update() == 1) {
            flash.addFlashAttribute("success", "Xóa tài khoản thành công!");
        }
        return "redirect:/Admin/Account/Index";
    }
}
