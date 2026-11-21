package com.internhub.cv;

import com.internhub.auth.AccountPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import static com.internhub.cv.CvModels.*;

@RestController
@RequestMapping("/api/company")
public class CompanyCvController {
    private final CvService service;
    public CompanyCvController(CvService service) { this.service = service; }
    @GetMapping("/internships/{id}/candidates")
    public ResponseEntity<CandidatePage> candidates(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable("id") long id,
            @RequestParam(name = "page", defaultValue = "0") int page, @RequestParam(name = "size", required = false) Integer size) {
        return CvResponses.json(service.candidates(principal.id(), id, page, size));
    }
    @GetMapping("/applications/{id}/cv")
    public ResponseEntity<Cv> cv(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable("id") long id) {
        return CvResponses.json(service.forApplication(principal.id(), id));
    }
    @GetMapping("/applications/{id}/cv/photo")
    public ResponseEntity<byte[]> photo(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable("id") long id) {
        return CvResponses.photo(service.photoForApplication(principal.id(), id));
    }
}
