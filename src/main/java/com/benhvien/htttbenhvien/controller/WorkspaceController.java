package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class WorkspaceController {

    @GetMapping("/workspace")
    String home(@AuthenticationPrincipal HospitalPrincipal user) {
        return "redirect:" + user.role().landingPage();
    }

    @GetMapping("/workspace/{slug}")
    String workspace(@PathVariable String slug) {
        Workspace current = Workspace.fromSlug(slug).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return "redirect:" + current.landingPage();
    }
}
