package com.internhub.tracking;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

final class TrackingResponses {
    private TrackingResponses() {}
    static <T> ResponseEntity<T> json(T body) { return json(body, HttpStatus.OK); }
    static <T> ResponseEntity<T> json(T body, HttpStatus status) {
        return ResponseEntity.status(status).header("Cache-Control", "no-store")
                .header("X-Content-Type-Options", "nosniff").contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
