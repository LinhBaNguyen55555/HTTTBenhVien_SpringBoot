package com.benhvien.htttbenhvien.dto.request;

public record RegistrationRequest(String name, String phone, String dob, String gender,
                                  String password, String confirmation, String activationCode) {
    @Override public String toString() { return "RegistrationRequest[redacted]"; }
}
