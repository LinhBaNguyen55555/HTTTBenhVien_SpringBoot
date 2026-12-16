package com.benhvien.htttbenhvien.controller;

import org.springframework.web.bind.annotation.GetMapping;

@SitePage
public class GuideController {
    @GetMapping({"/Guide", "/Guide/QuyTrinh"})
    String quyTrinh() { return "Guide/QuyTrinh"; }

    @GetMapping({"/Guide/BaoHiem"})
    String baoHiem() { return "Guide/BaoHiem"; }

    @GetMapping({"/Guide/ThamNuoi"})
    String thamNuoi() { return "Guide/ThamNuoi"; }
}
