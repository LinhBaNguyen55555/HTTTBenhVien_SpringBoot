package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.service.LabImageStorage;
import com.benhvien.htttbenhvien.service.LabResultAccess;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class LabResultImageController {
    private final LabImageStorage storage;
    private final LabResultAccess access;

    public LabResultImageController(LabImageStorage storage, LabResultAccess access) {
        this.storage = storage;
        this.access = access;
    }

    @GetMapping("/lab-results/{filename:.+}")
    public ResponseEntity<?> get(@PathVariable String filename, @AuthenticationPrincipal HospitalPrincipal user) {
        access.requireRead(user, filename);
        var stored = storage.load(filename);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(stored.mediaType())
                .body(stored.resource());
    }
}
