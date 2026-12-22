package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.catalog.CatalogImages;
import com.benhvien.htttbenhvien.dto.request.StaffAccountRequest;
import com.benhvien.htttbenhvien.dto.request.StaffProfileRequest;
import com.benhvien.htttbenhvien.dto.response.StaffAccountRow;
import com.benhvien.htttbenhvien.dto.response.StaffOption;
import com.benhvien.htttbenhvien.dto.response.StaffProfile;
import com.benhvien.htttbenhvien.repository.StaffAccountRepository;
import com.benhvien.htttbenhvien.security.HospitalAuthenticationProvider;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import com.benhvien.htttbenhvien.validation.InputRules;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class StaffAccountService {
    private final StaffAccountRepository repository;
    private final CatalogImages images;

    public StaffProfile profile(HospitalPrincipal user) {
        return repository.profile(user.accountId(), user.employeeId()).stream()
                .findFirst().orElseThrow(DoctorVisitService::missing);
    }

    @Transactional
    public Optional<String> updateProfile(HospitalPrincipal user, StaffProfileRequest request, MultipartFile avatar) {
        String current = repository.lockPassword(user.accountId(), user.employeeId())
                .orElseThrow(DoctorVisitService::missing);
        boolean changePassword = request.changesPassword();
        String error = null;
        if (request.name().isBlank()) error = "Vui lòng nhập họ và tên.";
        else if (request.name().length() > 100) error = "Họ và tên không được vượt quá 100 ký tự.";
        else if (request.phone() != null && request.phone().length() > 15) error = "Số điện thoại không được vượt quá 15 ký tự.";
        else if (request.email() != null && !request.email().isBlank() && !InputRules.validEmail(request.email().strip()))
            error = "Vui lòng nhập email hợp lệ.";
        else if (changePassword) {
            if (request.oldPassword().isEmpty() || request.newPassword().isEmpty()) error = "Vui lòng nhập cả mật khẩu cũ và mật khẩu mới để đổi mật khẩu.";
            else if (!HospitalAuthenticationProvider.matchesStaffPassword(request.oldPassword(), current)) error = "Mật khẩu cũ không chính xác.";
            else if (!request.newPassword().equals(request.confirmation())) error = "Mật khẩu xác nhận không khớp.";
        }
        String image = null;
        if (error == null && avatar != null && !avatar.isEmpty()) {
            try { image = images.saveEmployeeAvatar(avatar); }
            catch (IllegalArgumentException ex) { error = ex.getMessage(); }
        }
        if (error != null) return Optional.of(error);

        repository.updateProfile(request.name(), request.phone(), request.email() == null ? null : request.email().strip(), request.gender(), image, user.employeeId());
        if (changePassword) {
            repository.changePassword(user.accountId(), HospitalAuthenticationProvider.legacyStaffHash(request.newPassword()));
        }
        return Optional.empty();
    }

    public List<StaffAccountRow> search(String search, String role) {
        return repository.search(search, role);
    }

    public boolean toggle(int id) {
        return repository.toggle(id).orElseThrow(DoctorVisitService::missing);
    }

    public List<StaffOption> employeeOptions(Integer id) {
        return repository.employeeOptions(id);
    }

    public StaffAccountRow.Edit edit(int id) {
        return repository.edit(id).stream().findFirst().orElseThrow(DoctorVisitService::missing);
    }

    @Transactional
    public Optional<String> save(Integer id, StaffAccountRequest request) {
        Integer employee = request.employeeId();
        String username = request.username(), role = request.role();
        if (id != null && (!id.equals(request.postedId()) || repository.lockAccount(id) == 0)) throw DoctorVisitService.missing();
        String error = null;
        if (username.isBlank() || username.length() > 50) error = "Tên đăng nhập phải có từ 1 đến 50 ký tự.";
        else if (Workspace.fromStaffRole(role).isEmpty()) error = "Vui lòng chọn vai trò.";
        else if (id == null && request.initialPassword().isEmpty()) error = "Vui lòng nhập mật khẩu.";
        else if (employee == null || repository.employeeCount(employee) == 0) error = "Vui lòng chọn nhân viên.";
        else {
            int excluded = id == null ? -1 : id;
            if (repository.usernameCount(username, excluded) > 0) error = "Tên đăng nhập đã tồn tại.";
            else if (repository.employeeAccountCount(employee, excluded) > 0) error = "Nhân viên đã có tài khoản.";
        }
        if (error != null) return Optional.of(error);
        if (id == null) {
            repository.insert(employee, username, role, request.active(),
                    HospitalAuthenticationProvider.legacyStaffHash(request.initialPassword()));
        } else {
            repository.update(id, employee, username, role, request.active());
            if (!request.newPassword().isEmpty()) {
                repository.changePassword(id, HospitalAuthenticationProvider.legacyStaffHash(request.newPassword()));
            }
        }
        return Optional.empty();
    }

    public StaffAccountRow.Summary summary(int id) {
        return repository.summary(id).stream().findFirst().orElseThrow(DoctorVisitService::missing);
    }

    public boolean delete(int id) {
        return repository.delete(id) == 1;
    }
}
