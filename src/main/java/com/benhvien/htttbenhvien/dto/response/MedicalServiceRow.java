package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;

public record MedicalServiceRow(Integer ServiceID, String ServiceName, String Description,
                                BigDecimal BasePrice, BigDecimal minPrice, BigDecimal maxPrice) {}
