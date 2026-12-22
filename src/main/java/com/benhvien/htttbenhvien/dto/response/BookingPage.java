package com.benhvien.htttbenhvien.dto.response;

import java.util.List;

public record BookingPage(Patient patient, List<Patient> relatives, List<Doctor> doctors,
                          List<Department> departments, Integer selectedDept, Integer selectedDoctor) {
    public record Patient(Integer PatientID, String FullName, String Phone, String Email, String DOB,
                          Boolean Gender, String CitizenID, String BHYT_Code, String Address,
                          String Occupation, String WorkplaceOrSchool) {
        @Override public String toString() { return "Patient[redacted]"; }
    }
    public record Doctor(Integer EmpID, Integer DeptID, String FullName, String Specialty) {}
    public record Department(Integer DeptID, String DeptName) {}
}
