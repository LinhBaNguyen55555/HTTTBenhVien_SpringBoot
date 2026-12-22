package com.benhvien.htttbenhvien.dto.response;

public record DoctorCard(int EmpID, String FullName, String Specialty, String JobTitle,
                         String Phone, String Email, String DeptName, String initials, String avatar) {}
