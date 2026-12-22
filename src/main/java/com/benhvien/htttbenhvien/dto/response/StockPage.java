package com.benhvien.htttbenhvien.dto.response;

import java.util.List;

public record StockPage(List<? extends StockRow> rows, int activeCount, int outCount, int lowCount) {
    public record Expiry(String expiryText, boolean expired) {}
}
