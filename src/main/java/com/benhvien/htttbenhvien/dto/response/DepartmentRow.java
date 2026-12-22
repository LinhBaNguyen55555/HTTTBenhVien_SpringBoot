package com.benhvien.htttbenhvien.dto.response;

public record DepartmentRow(Integer DeptID, String DeptName, String Location, String DeptTypeIDLabel,
                            String badge, int employeeCount, int roomCount) {}
