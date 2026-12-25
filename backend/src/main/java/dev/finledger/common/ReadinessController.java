package dev.finledger.common;

import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReadinessController {
    private final JdbcTemplate jdbc;
    public ReadinessController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping("/api/v1/readiness")
    public ResponseEntity<Map<String, String>> readiness() {
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(Map.of("status", "UP"));
        } catch (DataAccessException ex) {
            return ResponseEntity.status(503).header("Cache-Control", "no-store")
                .body(Map.of("status", "DOWN"));
        }
    }
}
