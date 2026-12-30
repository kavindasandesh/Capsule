package com.capsule.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/test-security")
public class TestSecurityController {

    @GetMapping("/admin-test")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> adminOnly() {
        return ResponseEntity.ok(Map.of("access", "granted", "role", "ADMIN"));
    }

    @GetMapping("/patient-test")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<Map<String, String>> patientOnly() {
        return ResponseEntity.ok(Map.of("access", "granted", "role", "PATIENT"));
    }

    @GetMapping("/donor-test")
    @PreAuthorize("hasRole('DONOR')")
    public ResponseEntity<Map<String, String>> donorOnly() {
        return ResponseEntity.ok(Map.of("access", "granted", "role", "DONOR"));
    }

    @GetMapping("/doctor-test")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<Map<String, String>> doctorOnly() {
        return ResponseEntity.ok(Map.of("access", "granted", "role", "DOCTOR"));
    }

    @GetMapping("/approved-test")
    @PreAuthorize("@userSecurity.isApproved(principal.id)")
    public ResponseEntity<Map<String, String>> approvedOnly() {
        return ResponseEntity.ok(Map.of("access", "granted", "status", "APPROVED"));
    }

    @GetMapping("/forced-error")
    public ResponseEntity<Void> forcedError() {
        throw new RuntimeException("Sensitive internal database failure at com.secret.DatabaseCluster: line 42");
    }
}
