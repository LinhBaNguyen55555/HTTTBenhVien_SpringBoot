package com.benhvien.htttbenhvien.dto.response;

public record EmployeeRow(Integer EmpID, String FullName, String AvatarUrl, Boolean Gender,
                          String AcademicTitle, String JobTitle, String Specialty, String Phone,
                          String Email, String DeptName, int doctorCount, int nurseCount) {}
