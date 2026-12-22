package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;

public record RoomBed(Integer BedID, String BedNumber, BigDecimal PricePerDay, Boolean IsOccupied) {}
