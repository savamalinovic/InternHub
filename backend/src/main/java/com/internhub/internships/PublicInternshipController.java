package com.internhub.internships;

import org.springframework.web.bind.annotation.*;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import static com.internhub.internships.InternshipModels.*;

@RestController
@RequestMapping("/api/public/internships")
public class PublicInternshipController {
    private final InternshipService service;
    public PublicInternshipController(InternshipService service) { this.service = service; }
    @GetMapping("/{id}")
    public ResponseEntity<Internship> detail(@PathVariable("id") long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.published(id));
    }
}
