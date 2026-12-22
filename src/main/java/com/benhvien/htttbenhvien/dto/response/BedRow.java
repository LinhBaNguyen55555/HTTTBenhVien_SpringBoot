package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;

public record BedRow(Integer BedID, String BedNumber, BigDecimal PricePerDay, Boolean IsOccupied,
                     String RoomNumber, String DeptName) {}
