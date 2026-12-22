package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;
import java.sql.Date;

public sealed interface StockRow {
    int activeCount();
    int outCount();
    int lowCount();

    record Medicine(Integer MedicineID, String MedicineCode, String MedicineName, String ActiveIngredient,
                    String ImageUrl, String Unit, BigDecimal Price, Integer StockQuantity, Date ExpiryDate,
                    Boolean IsActive, String expiryText, boolean expired,
                    int activeCount, int outCount, int lowCount) implements StockRow {}

    record Supply(Integer SupplyID, String SupplyName, String Supplier, String Unit, BigDecimal UnitPrice,
                  Integer StockQuantity, Date ExpiryDate, Boolean IsActive, String expiryText, boolean expired,
                  int activeCount, int outCount, int lowCount) implements StockRow {}
}
