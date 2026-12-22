package com.benhvien.htttbenhvien.dto.response;

import java.math.BigDecimal;

public record PaymentOrder(int invoice, BigDecimal amount) {}
