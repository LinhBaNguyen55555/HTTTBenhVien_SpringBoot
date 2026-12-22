package com.benhvien.htttbenhvien.dto.response;

import java.util.List;
import java.util.Map;

public record PharmacyBoard(List<Map<String,Object>> pendingPrescriptions, List<Map<String,Object>> dispensedToday,
                            Map<Integer,List<Line>> linesById, int totalMedicines, List<PharmacyStock> lowStockMedicines,
                            List<PharmacyStock> expiringMedicines, List<PharmacyStock> expiredMedicines,
                            List<PharmacyStock.Supply> lowStockSupplies, boolean paymentLedgerEnabled) {
    public record Line(int PrescriptionID, String MedicineName, Integer Quantity, String Dosage, Integer StockQuantity) {
        @Override public String toString() { return "PharmacyLine[redacted]"; }
    }

    public int totalAlerts() {
        return lowStockMedicines.size() + expiringMedicines.size() + expiredMedicines.size();
    }

    @Override public String toString() { return "PharmacyBoard[redacted]"; }
}
