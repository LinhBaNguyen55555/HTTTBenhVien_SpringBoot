package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.service.LabImageStorage;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LabResultImageController {
    private final LabImageStorage storage;

    public LabResultImageController(LabImageStorage storage) {
        this.storage = storage;
    }

    @GetMapping("/lab-results/{filename:.+}")
    public ResponseEntity<?> get(@PathVariable String filename) {
        var stored = storage.load(filename);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(stored.mediaType())
                .body(stored.resource());
    }
}
