package com.benhvien.htttbenhvien.dto.response;

import java.util.List;

public record ContactSummary(List<ContactRow> contacts, long unresolved, long resolved) {}
