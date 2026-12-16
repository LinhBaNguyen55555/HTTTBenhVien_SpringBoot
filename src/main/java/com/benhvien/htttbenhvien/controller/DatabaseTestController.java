package com.benhvien.htttbenhvien.controller;

import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DatabaseTestController {

    private final JdbcTemplate jdbcTemplate;

    public DatabaseTestController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/test-db")
    public Map<String, String> testDatabase() {
        String database = jdbcTemplate.queryForObject("SELECT DB_NAME()", String.class);
        return Map.of("status", "UP", "database", database);
    }
}
