package com.capsule.controller;

import com.capsule.dto.HealthResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Health", description = "System health check endpoint")
public class HealthController {

    @Value("${spring.application.name:capsule-backend}")
    private String applicationName;

    @Value("${spring.profiles.active:dev}")
    private String activeProfile;

    @GetMapping("/health")
    @Operation(summary = "Health check", description = "Returns 200 OK and system status when the service is healthy")
    public ResponseEntity<HealthResponse> checkHealth() {
        HealthResponse response = HealthResponse.builder()
                .status("UP")
                .application(applicationName)
                .profile(activeProfile)
                .timestamp(OffsetDateTime.now(ZoneOffset.UTC))
                .build();
        return ResponseEntity.ok(response);
    }
}
