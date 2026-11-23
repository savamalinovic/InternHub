package com.internhub.applications;

import com.internhub.auth.AccountPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import static com.internhub.applications.ApplicationModels.*;

@RestController
@RequestMapping("/api/company/applications")
public class CompanyApplicationController {
    private final ApplicationService service;
    public CompanyApplicationController(ApplicationService service) { this.service = service; }
    @PostMapping("/{id}/decision")
    public ResponseEntity<Application> decide(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable("id") long id,
            @RequestBody Decision decision) {
        return ApplicationResponses.json(service.decide(principal.id(), id, decision));
    }
}
