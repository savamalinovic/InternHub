package com.internhub.recommendations;

import com.internhub.auth.AccountPrincipal;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import static com.internhub.recommendations.RecommendationModels.*;

@RestController
@RequestMapping("/api/student/recommendations")
public class StudentRecommendationController {
    private final RecommendationService service;
    public StudentRecommendationController(RecommendationService service) { this.service = service; }
    @GetMapping
    public ResponseEntity<Page> current(@AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", required = false) Integer size,
            @RequestParam(name = "q", required = false) String search) {
        return response(service.current(principal.id(), page, size, search));
    }
    @PostMapping
    public ResponseEntity<Page> generate(@AuthenticationPrincipal AccountPrincipal principal) {
        return response(service.generate(principal.id()));
    }
    private static <T> ResponseEntity<T> response(T body) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).header("Cache-Control", "no-store")
                .header("X-Content-Type-Options", "nosniff").body(body);
    }
}
