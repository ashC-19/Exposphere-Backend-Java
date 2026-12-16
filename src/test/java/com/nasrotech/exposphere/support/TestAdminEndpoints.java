package com.nasrotech.exposphere.support;

import java.util.Map;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test-only admin endpoints (4.1 has no real admin endpoints yet): they prove the rules that every
 * {@code /api/v1/admin/**} endpoint gets. Imported explicitly with {@code @Import}; never part of the application.
 */
@TestComponent
@RestController
public class TestAdminEndpoints {

    @GetMapping("/api/v1/admin/test/ping")
    public ResponseEntity<Map<String, String>> ping() {
        return ResponseEntity.ok(Map.of("pong", "yes"));
    }

    @PostMapping("/api/v1/admin/test/ping")
    public ResponseEntity<Map<String, String>> change() {
        return ResponseEntity.ok(Map.of("changed", "yes"));
    }

    @GetMapping("/api/v1/admin/test/admin-only")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> adminOnly() {
        return ResponseEntity.ok(Map.of("admin", "yes"));
    }
}
