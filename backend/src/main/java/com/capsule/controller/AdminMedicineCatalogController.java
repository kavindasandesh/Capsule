package com.capsule.controller;

import com.capsule.domain.DosageForm;
import com.capsule.dto.MedicineCatalogRequest;
import com.capsule.dto.MedicineCatalogResponse;
import com.capsule.dto.PageResponse;
import com.capsule.exception.BadRequestException;
import com.capsule.security.UserPrincipal;
import com.capsule.service.MedicineCatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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

    @GetMapping
    @Operation(summary = "List all catalog entries (including inactive) for administrators")
    public ResponseEntity<PageResponse<MedicineCatalogResponse>> listAll(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String handlingClass,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 20, sort = "displayName", direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(PageResponse.of(
                catalogService.searchAdminCatalog(q, category, handlingClass, active, pageable)));
    }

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

    @PostMapping("/{id}/dosage-forms")
    @Operation(summary = "Add an allowed dosage form to a catalog entry")
    public ResponseEntity<MedicineCatalogResponse> addDosageForm(
            @PathVariable UUID id,
            @RequestParam(required = false) DosageForm dosageForm,
            @RequestBody(required = false) Map<String, String> body,
            @AuthenticationPrincipal UserPrincipal principal) {
        DosageForm targetForm = dosageForm;
        if (targetForm == null && body != null) {
            String formStr = body.getOrDefault("dosageForm", body.get("dosage_form"));
            if (formStr != null) {
                targetForm = DosageForm.valueOf(formStr.trim().toUpperCase());
            }
        }
        if (targetForm == null) {
            throw new BadRequestException("dosageForm is required");
        }
        return ResponseEntity.ok(catalogService.addDosageForm(id, targetForm, principal.getId()));
    }

    @DeleteMapping("/{id}/dosage-forms/{dosageForm}")
    @Operation(summary = "Remove an allowed dosage form from a catalog entry (refused with 409 if referenced)")
    public ResponseEntity<MedicineCatalogResponse> removeDosageForm(
            @PathVariable UUID id,
            @PathVariable DosageForm dosageForm,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(catalogService.removeDosageForm(id, dosageForm, principal.getId()));
    }
}
