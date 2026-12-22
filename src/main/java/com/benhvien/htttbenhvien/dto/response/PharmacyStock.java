package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;

public record PharmacyStock(String MedicineName, String ActiveIngredient, String Unit, Integer StockQuantity,
                            BigDecimal Price, String expiry, Long daysLeft) {
    public record Supply(String SupplyName, String Unit, Integer StockQuantity, String Supplier) {}
}
