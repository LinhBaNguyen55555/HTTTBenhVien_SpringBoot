package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.dto.response.DatabaseStatus;
import com.benhvien.htttbenhvien.service.DatabaseStatusService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class DatabaseTestController {
    private final DatabaseStatusService database;

    @GetMapping("/test-db")
    public DatabaseStatus testDatabase() {
        return database.status();
    }
}
