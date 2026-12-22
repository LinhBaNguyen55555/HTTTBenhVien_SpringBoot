package com.benhvien.htttbenhvien.dto.response;

import java.util.List;

public record Menu(int id, Integer parent, String label, String url, List<Menu> children) {}
