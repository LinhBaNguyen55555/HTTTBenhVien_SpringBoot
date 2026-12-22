package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.response.DatabaseStatus;
import com.benhvien.htttbenhvien.repository.DatabaseStatusRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DatabaseStatusService {
    private final DatabaseStatusRepository repository;

    public DatabaseStatus status() {
        return new DatabaseStatus("UP", repository.databaseName());
    }
}
