package com.benhvien.htttbenhvien.dto.response;

import java.util.List;

public record DoctorQueue(List<Visit> queue, List<LabFollowUp> waitingLab, List<LabFollowUp> completedLab,
                          long waiting) {
    public record Visit(Integer AppId, Integer RecordId, Integer PatientId, String TimeSlot, String Reason,
                        String Type, Boolean IsExamined, String PatientName, String Phone, Boolean Gender,
                        Boolean IsLate) {}
    public record LabFollowUp(Integer RecordId, Integer AppId, String PatientName, String Phone,
                              String OrderedServices, int done) {}
}
