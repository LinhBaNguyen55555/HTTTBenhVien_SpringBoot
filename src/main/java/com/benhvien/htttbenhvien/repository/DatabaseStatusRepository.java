package com.benhvien.htttbenhvien.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class DatabaseStatusRepository {
    private final JdbcClient db;

    public String databaseName() {
        return db.sql("SELECT DB_NAME()").query(String.class).single();
    }
}
