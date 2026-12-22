package com.benhvien.htttbenhvien.dto.response;

public record ServiceOrderRow(Integer RsId, Integer RecordID, Integer ServiceID, Integer DoctorID,
                              String ResultValue, String ResultImages, String Status, String ExecuteDate,
                              String dateShort, String dateFull, String PatientName, String ServiceName,
                              String DoctorName, String displayStatus) {
    public Integer getRecordId() { return RecordID; }
    public Integer getServiceId() { return ServiceID; }
    public Integer getDoctorId() { return DoctorID; }
    @Override public String toString() { return "ServiceOrderRow[redacted]"; }
}
