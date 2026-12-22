package com.benhvien.htttbenhvien.dto.response;

import java.util.List;

public record AppointmentOptions(List<Option> patients, List<Option> schedules) {
    public record Option(Integer id, String label) {}
}
