package com.capsule.controller;

import com.capsule.dto.RegisterDeviceTokenRequest;
import com.capsule.security.UserPrincipal;
import com.capsule.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/devices")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
@Tag(name = "Device Tokens", description = "Endpoints for registering and unregistering mobile push notification device tokens")
public class DeviceTokenController {

    private final NotificationService notificationService;

    @PostMapping
    @Operation(summary = "Register device token", description = "Upsert a device token for push notification delivery")
    public ResponseEntity<Map<String, String>> registerDevice(
            @Valid @RequestBody RegisterDeviceTokenRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        notificationService.registerDeviceToken(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", "Device token registered successfully"));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete device token", description = "Remove a registered device token (owner only)")
    public ResponseEntity<Void> deleteDevice(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        notificationService.deleteDeviceToken(id, principal.getId());
        return ResponseEntity.noContent().build();
    }
}
