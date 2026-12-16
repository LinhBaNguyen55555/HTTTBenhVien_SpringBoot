package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.service.*;
import java.io.IOException;
import java.nio.file.Files;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class PatientAvatarController {
    private final PatientDirectoryService directory;
    private final PatientProfileService profiles;
    private final PatientProfileEditor editor;

    public PatientAvatarController(PatientDirectoryService directory,PatientProfileService profiles,PatientProfileEditor editor) {
        this.directory=directory;
        this.profiles=profiles;
        this.editor=editor;
    }

    @GetMapping("/Admin/Patient/Avatar/{id}")
    ResponseEntity<?> staff(@AuthenticationPrincipal HospitalPrincipal user,@PathVariable int id) throws IOException {
        return image((String)directory.patient(id,user).get("AvatarUrl"));
    }

    @GetMapping("/Profile/Avatar/{id}")
    ResponseEntity<?> family(@AuthenticationPrincipal HospitalPrincipal user,@PathVariable int id) throws IOException {
        return image(profiles.member(user.patientId(),id).getAvatarUrl());
    }

    private ResponseEntity<?> image(String name) throws IOException {
        var file=editor.avatar(name);
        if (file == null) return ResponseEntity.status(HttpStatus.FOUND)
                .location(java.net.URI.create("/admin/vendor/fontawesome-free/svgs/solid/user-circle.svg")).build();
        String type = name.toLowerCase(java.util.Locale.ROOT).endsWith(".avif")
                ? "image/avif" : Files.probeContentType(file);
        if (type == null || !java.util.Set.of("image/jpeg","image/png","image/avif","image/webp").contains(type)) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(type)).body(new FileSystemResource(file));
    }
}
