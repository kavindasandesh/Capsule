package com.capsule.controller;

import com.capsule.dto.MedicineCatalogRequest;
import com.capsule.dto.MedicineCatalogResponse;
import com.capsule.security.UserPrincipal;
import com.capsule.service.MedicineCatalogService;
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
@RequestMapping("/api/v1/admin/catalog")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Medicine Catalog", description = "Administrative medicine catalog management")
public class AdminMedicineCatalogController {

    private final MedicineCatalogService catalogService;

    @PostMapping
    @Operation(summary = "Create a new catalog entry")
    public ResponseEntity<MedicineCatalogResponse> create(
            @Valid @RequestBody MedicineCatalogRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(catalogService.createEntry(request, principal.getId()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing catalog entry")
    public ResponseEntity<MedicineCatalogResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody MedicineCatalogRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(catalogService.updateEntry(id, request, principal.getId()));
    }

    @PatchMapping("/{id}/active")
    @Operation(summary = "Activate or deactivate a catalog entry (no hard delete)")
    public ResponseEntity<MedicineCatalogResponse> setActive(
            @PathVariable UUID id,
            @RequestBody Map<String, Boolean> body,
            @AuthenticationPrincipal UserPrincipal principal) {
        boolean active = body.getOrDefault("active", true);
        return ResponseEntity.ok(catalogService.setActiveStatus(id, active, principal.getId()));
    }
}
