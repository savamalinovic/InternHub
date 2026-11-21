package com.internhub.applications;

import com.internhub.auth.AccountPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import static com.internhub.applications.ApplicationModels.*;

@RestController
@RequestMapping("/api/student")
public class StudentApplicationController {
    private final ApplicationService service;
    public StudentApplicationController(ApplicationService service) { this.service = service; }

    @GetMapping("/internships")
    public ResponseEntity<Page<Internship>> catalog(@AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam(name = "page", defaultValue = "0") int page, @RequestParam(name = "size", required = false) Integer size,
            @RequestParam(name = "q", required = false) String title,
            @RequestParam(name = "companyId", required = false) Long companyId,
            @RequestParam(name = "technologyId", required = false) Long technologyId) {
        return ApplicationResponses.json(service.catalog(principal.id(), page, size, title, companyId, technologyId));
    }
    @GetMapping("/internships/filters")
    public ResponseEntity<Filters> filters(@AuthenticationPrincipal AccountPrincipal principal) {
        return ApplicationResponses.json(service.filters(principal.id()));
    }
    @GetMapping("/internships/{id}")
    public ResponseEntity<Internship> detail(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable("id") long id) {
        return ApplicationResponses.json(service.detail(principal.id(), id));
    }
    @PostMapping("/internships/{id}/applications")
    public ResponseEntity<Application> apply(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable("id") long id) {
        return ApplicationResponses.json(service.apply(principal.id(), id), HttpStatus.CREATED);
    }
    @GetMapping("/applications")
    public ResponseEntity<Page<Application>> history(@AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam(name = "page", defaultValue = "0") int page, @RequestParam(name = "size", required = false) Integer size,
            @RequestParam(name = "q", required = false) String title) {
        return ApplicationResponses.json(service.history(principal.id(), page, size, title));
    }
    @GetMapping("/applications/{id}")
    public ResponseEntity<Application> application(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable("id") long id) {
        return ApplicationResponses.json(service.application(principal.id(), id));
    }
}
