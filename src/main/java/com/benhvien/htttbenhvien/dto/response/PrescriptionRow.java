package com.benhvien.htttbenhvien.dto.response;

import java.util.List;

public record PrescriptionRow(Integer PrescriptionId, String dateShort, String DoctorName,
                              String PatientName, String Status, String displayStatus,
                              int lineCount, List<Preview> preview) {
    public record Preview(Integer PrescriptionID, String MedicineName, Integer Quantity) {
        @Override public String toString() { return "Preview[redacted]"; }
    }

    @Override public String toString() { return "PrescriptionRow[redacted]"; }
}
