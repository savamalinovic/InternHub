package com.internhub.internships;

import com.internhub.auth.AccountPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import static com.internhub.internships.InternshipModels.*;

@RestController
@RequestMapping("/api/company/internships")
public class CompanyInternshipController {
    private final InternshipService service;
    public CompanyInternshipController(InternshipService service) { this.service = service; }

    @GetMapping
    public Page list(@AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", required = false) Integer size) {
        return service.companyList(principal.id(), page, size);
    }
    @GetMapping("/{id}")
    public Internship detail(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable("id") long id) {
        return service.own(principal.id(), id);
    }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Internship create(@AuthenticationPrincipal AccountPrincipal principal, @RequestBody WriteRequest request) {
        return service.create(principal.id(), request);
    }
    @PutMapping("/{id}")
    public Internship update(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable("id") long id,
            @RequestBody WriteRequest request) { return service.update(principal.id(), id, request); }
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable("id") long id) { service.delete(principal.id(), id); }
}
