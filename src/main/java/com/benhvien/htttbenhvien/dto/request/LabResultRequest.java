package com.benhvien.htttbenhvien.dto.request;

public record LabResultRequest(int id, String value, String images, boolean update) {
    @Override public String toString() { return "LabResultRequest[redacted]"; }
}
