package com.internhub.system;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.dao.DataAccessException;

@RestController
public class SystemStatusController {
    private final JdbcTemplate jdbc;

    public SystemStatusController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/system/status")
    public ResponseEntity<Map<String, String>> status() {
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return ResponseEntity.ok(Map.of("application", "InternHub", "status", "UP", "database", "UP"));
        } catch (DataAccessException exception) {
            return ResponseEntity.status(503).body(Map.of("application", "InternHub", "status", "DOWN", "database", "DOWN"));
        }
    }
}
