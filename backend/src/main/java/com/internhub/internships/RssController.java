package com.internhub.internships;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RssController {
    private final InternshipService service;
    private final RssWriter writer;
    public RssController(InternshipService service, RssWriter writer) { this.service = service; this.writer = writer; }
    @GetMapping(value = "/rss/internships.xml", produces = "application/rss+xml;charset=UTF-8")
    public ResponseEntity<byte[]> feed() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType("application/rss+xml;charset=UTF-8"))
                .body(writer.write(service.feed()));
    }
}
