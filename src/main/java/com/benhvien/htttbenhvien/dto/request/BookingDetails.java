package com.benhvien.htttbenhvien.dto.request;

import java.time.LocalDate;

/** Các trường đã kiểm tra trước khi cập nhật thông tin khi đặt khám. */
public record BookingDetails(String citizenId, String bhytCode, String address, String occupation,
                             String workplaceOrSchool, String email, LocalDate dob, Boolean gender) {
    public boolean empty() {
        return citizenId == null && bhytCode == null && address == null && occupation == null
                && workplaceOrSchool == null && email == null && dob == null && gender == null;
    }

    @Override public String toString() { return "BookingDetails[redacted]"; }
}
