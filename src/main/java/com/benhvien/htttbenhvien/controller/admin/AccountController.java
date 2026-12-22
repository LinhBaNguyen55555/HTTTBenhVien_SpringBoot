package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.dto.request.StaffAccountRequest;
import com.benhvien.htttbenhvien.dto.request.StaffProfileRequest;
import com.benhvien.htttbenhvien.dto.response.StaffProfile;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.service.DoctorVisitService;
import com.benhvien.htttbenhvien.service.StaffAccountService;
import java.util.Set;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller("adminAccountController")
@RequestMapping("/Admin/Account")
public class AccountController {
    private final StaffAccountService accounts;

    public AccountController(StaffAccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/AccessDenied")
    @ResponseStatus(org.springframework.http.HttpStatus.FORBIDDEN)
    String accessDenied() {
        return "error/403";
    }

    @GetMapping("/Profile")
    String profile(@AuthenticationPrincipal HospitalPrincipal user, Model model) {
        var row = accounts.profile(user);
        model.addAttribute("profile", row);
        model.addAttribute("avatar", row.avatarPath());
        return "Areas/Admin/Account/Profile";
    }

    @PostMapping("/Profile")
    public String updateProfile(@AuthenticationPrincipal HospitalPrincipal user,
            @RequestParam("FullName") String name, @RequestParam(name="Phone",required=false) String phone,
            @RequestParam(name="Email",required=false) String email, @RequestParam(name="Gender",required=false) Boolean gender,
            @RequestParam(name="OldPassword",defaultValue="") String oldPassword,
            @RequestParam(name="NewPassword",defaultValue="") String newPassword,
            @RequestParam(name="ConfirmNewPassword",defaultValue="") String confirm,
            @RequestParam(name="AvatarFile",required=false) MultipartFile avatar, Model model, RedirectAttributes flash) {
        var request = new StaffProfileRequest(name, phone, email, gender, oldPassword, newPassword, confirm);
        var error = accounts.updateProfile(user, request, avatar);
        if (error.isPresent()) {
            var saved = accounts.profile(user);
            model.addAttribute("error", error.get());
            model.addAttribute("avatar", saved.avatarPath());
            model.addAttribute("profile", new StaffProfile(name, email, phone, gender,
                    saved.AvatarUrl(), saved.RoleName(), saved.DeptName()));
            return "Areas/Admin/Account/Profile";
        }
        flash.addFlashAttribute("success", request.changesPassword() ? "Cập nhật thông tin và mật khẩu thành công!" : "Cập nhật thông tin thành công!");
        return "redirect:/Admin/Account/Profile";
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,@RequestParam(defaultValue="") String roleFilter,Model model){
        var rows=accounts.search(searchString, roleFilter);
        model.addAttribute("rows",rows);
        model.addAttribute("active",rows.stream().filter(r->Boolean.TRUE.equals(r.IsActive())).count());
        model.addAttribute("locked",rows.stream().filter(r->Boolean.FALSE.equals(r.IsActive())).count());
        model.addAttribute("admins",rows.stream().filter(r->"Admin".equals(r.RoleName())).count());
        model.addAttribute("searchString",searchString);
        model.addAttribute("roleFilter",roleFilter);
        return "Areas/Admin/Account/Index";
    }
    @PostMapping({"/ToggleStatus","/ToggleStatus/{key}"})
    String toggle(@PathVariable(required=false) Integer key,@RequestParam(required=false) Integer id,RedirectAttributes flash){
        Integer account=key==null?id:key;
        if(account==null) throw DoctorVisitService.missing();
        boolean active = accounts.toggle(account);
        flash.addFlashAttribute("success",active?"Đã mở khóa tài khoản!":"Đã khóa tài khoản!");
        return "redirect:/Admin/Account/Index";
    }

    private static final Set<String> FORM_ROLES = Set.of("Admin", "Doctor", "Nurse", "Receptionist");

    private String form(Integer id, Integer employee, String username, String role, boolean active, Model model) {
        var employees = accounts.employeeOptions(id);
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
        var row = accounts.edit(id);
        return form(id, row.EmpID(), row.Username(), row.RoleName(), Boolean.TRUE.equals(row.IsActive()), model);
    }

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
        var request = new StaffAccountRequest(postedId, employee, username, role, active, initialPassword, newPassword);
        var error = accounts.save(id, request);
        if (error.isPresent()) {
            model.addAttribute("error", error.get());
            return form(id, employee, username, role, active, model);
        }
        flash.addFlashAttribute("success", id == null ? "Tạo tài khoản thành công!" : "Cập nhật tài khoản thành công!");
        return "redirect:/Admin/Account/Index";
    }

    @GetMapping("/Delete/{id}")
    String delete(@PathVariable int id, Model model) {
        model.addAttribute("account", accounts.summary(id));
        return "Areas/Admin/Account/Delete";
    }

    @PostMapping("/Delete/{id}")
    String confirmDelete(@PathVariable int id, RedirectAttributes flash) {
        if (accounts.delete(id)) {
            flash.addFlashAttribute("success", "Xóa tài khoản thành công!");
        }
        return "redirect:/Admin/Account/Index";
    }
}
