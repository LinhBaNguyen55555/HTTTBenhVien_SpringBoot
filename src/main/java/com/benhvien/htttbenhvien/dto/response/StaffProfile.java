package com.benhvien.htttbenhvien.dto.response;

public record StaffProfile(String FullName, String Email, String Phone, Boolean Gender,
                           String AvatarUrl, String RoleName, String DeptName) {
    public String avatarPath() {
        return "/assets/img/imagedoctor/" + (AvatarUrl == null || AvatarUrl.isBlank() ? "default-avatar.jpg" : AvatarUrl);
    }
    @Override public String toString() { return "StaffProfile[redacted]"; }
}
