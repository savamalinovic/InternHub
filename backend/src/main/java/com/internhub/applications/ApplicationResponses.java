package com.internhub.applications;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

final class ApplicationResponses {
    private ApplicationResponses() {}
    static <T> ResponseEntity<T> json(T body) { return json(body, HttpStatus.OK); }
    static <T> ResponseEntity<T> json(T body, HttpStatus status) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).header("Cache-Control", "no-store")
                .header("X-Content-Type-Options", "nosniff").body(body);
    }
}
