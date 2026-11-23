package com.internhub.tracking;

import com.internhub.auth.AccountPrincipal;
import com.internhub.auth.Role;
import java.time.LocalDate;
import java.util.Locale;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import static com.internhub.tracking.TrackingModels.*;

@RestController
public class TrackingController {
    private static final String PRACTICES = "/api/{portal:student|company|faculty}/practices";
    private final TrackingService service;
    public TrackingController(TrackingService service) { this.service = service; }

    @GetMapping(PRACTICES)
    public ResponseEntity<Page<Practice>> practices(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable("portal") String portal, @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", required = false) Integer size, @RequestParam(name = "q", required = false) String search) {
        return TrackingResponses.json(service.practices(role(principal, portal), principal.id(), page, size, search));
    }
    @GetMapping(PRACTICES + "/{id}")
    public ResponseEntity<Detail> detail(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable("portal") String portal, @PathVariable("id") long id) {
        return TrackingResponses.json(service.detail(role(principal, portal), principal.id(), id));
    }
    @GetMapping(PRACTICES + "/{id}/entries")
    public ResponseEntity<Page<Entry>> entries(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable("portal") String portal, @PathVariable("id") long id,
            @RequestParam(name = "page", defaultValue = "0") int page, @RequestParam(name = "size", required = false) Integer size,
            @RequestParam(name = "q", required = false) String search) {
        return TrackingResponses.json(service.entries(role(principal, portal), principal.id(), id, page, size, search));
    }
    @GetMapping(PRACTICES + "/{id}/entries/{weekStart}")
    public ResponseEntity<Entry> entry(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable("portal") String portal, @PathVariable("id") long id,
            @PathVariable("weekStart") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart) {
        return TrackingResponses.json(service.entry(role(principal, portal), principal.id(), id, weekStart));
    }
    @PutMapping("/api/student/practices/{id}/entries/{weekStart}")
    public ResponseEntity<Entry> saveEntry(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable("id") long id,
            @PathVariable("weekStart") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart,
            @RequestBody EntryRequest request) {
        role(principal, "student");
        return TrackingResponses.json(service.saveEntry(principal.id(), id, weekStart, request));
    }
    @DeleteMapping("/api/student/practices/{id}/entries/{weekStart}")
    public ResponseEntity<Void> deleteEntry(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable("id") long id,
            @PathVariable("weekStart") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart,
            @RequestParam("revision") int revision) {
        role(principal, "student");
        service.deleteEntry(principal.id(), id, weekStart, revision);
        return ResponseEntity.noContent().header("Cache-Control", "no-store").header("X-Content-Type-Options", "nosniff").build();
    }
    @PutMapping("/api/{portal:company|faculty}/practices/{id}/evaluation")
    public ResponseEntity<Evaluation> saveEvaluation(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable("portal") String portal, @PathVariable("id") long id, @RequestBody EvaluationRequest request) {
        return TrackingResponses.json(service.saveEvaluation(role(principal, portal), principal.id(), id, request));
    }
    private static Role role(AccountPrincipal principal, String portal) {
        Role role = Role.valueOf(portal.toUpperCase(Locale.ROOT));
        if (principal == null || principal.role() != role) throw TrackingException.forbidden();
        return role;
    }
}
