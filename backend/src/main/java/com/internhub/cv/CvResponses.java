package com.internhub.cv;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import static com.internhub.cv.CvModels.*;

final class CvResponses {
    private CvResponses() {}
    static <T> ResponseEntity<T> json(T body) {
        return ResponseEntity.ok().header("Cache-Control", "no-store").header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.APPLICATION_JSON).body(body);
    }
    static ResponseEntity<byte[]> photo(Photo photo) {
        return ResponseEntity.ok().header("Cache-Control", "no-store").header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType(photo.contentType())).contentLength(photo.bytes().length).body(photo.bytes());
    }
}
