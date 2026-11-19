package com.internhub.cv;

import com.internhub.auth.AccountPrincipal;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import static com.internhub.cv.CvModels.*;

@RestController
@RequestMapping("/api/student/cv")
public class StudentCvController {
    private final CvService service;
    public StudentCvController(CvService service) { this.service = service; }
    @GetMapping
    public ResponseEntity<Cv> own(@AuthenticationPrincipal AccountPrincipal principal) { return CvResponses.json(service.own(principal.id())); }
    @PutMapping
    public ResponseEntity<Cv> save(@AuthenticationPrincipal AccountPrincipal principal, @RequestBody WriteRequest request) {
        return CvResponses.json(service.save(principal.id(), request));
    }
    @GetMapping("/photo")
    public ResponseEntity<byte[]> photo(@AuthenticationPrincipal AccountPrincipal principal) { return CvResponses.photo(service.ownPhoto(principal.id())); }
    @PostMapping(value = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Cv> upload(@AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam("revision") int revision, @RequestParam("photo") MultipartFile photo) {
        return CvResponses.json(service.uploadPhoto(principal.id(), revision, photo));
    }
    @DeleteMapping("/photo")
    public ResponseEntity<Cv> delete(@AuthenticationPrincipal AccountPrincipal principal, @RequestParam("revision") int revision) {
        return CvResponses.json(service.deletePhoto(principal.id(), revision));
    }
}
