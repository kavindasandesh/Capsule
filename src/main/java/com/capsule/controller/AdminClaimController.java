package com.capsule.controller;

import com.capsule.domain.ClaimStatus;
import com.capsule.dto.*;
import com.capsule.security.UserPrincipal;
import com.capsule.service.AdminClaimService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/claims")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Claims Management", description = "Endpoints for administrators to review, approve/reject claims, arrange handovers, and request clinical reviews")
public class AdminClaimController {

    private final AdminClaimService adminClaimService;

    @GetMapping("/pending")
    @Operation(summary = "Get pending claims queue", description = "Retrieve paginated list of claims awaiting administrative review")
    public ResponseEntity<PageResponse<ClaimResponse>> getPendingClaims(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(adminClaimService.getPendingClaims(pageable));
    }

    @GetMapping
    @Operation(summary = "List all claims", description = "Retrieve paginated list of claims filterable by status")
    public ResponseEntity<PageResponse<ClaimResponse>> getClaims(
            @RequestParam(required = false) ClaimStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(adminClaimService.getClaims(status, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get claim details", description = "Retrieve comprehensive details for a specific claim")
    public ResponseEntity<ClaimResponse> getClaimDetail(@PathVariable UUID id) {
        return ResponseEntity.ok(adminClaimService.getClaimDetail(id));
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Approve claim", description = "Approve a claim, reserving listing inventory under pessimistic lock")
    public ResponseEntity<ClaimResponse> approveClaim(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminClaimService.approveClaim(id, principal.getId()));
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Reject claim", description = "Reject a claim with a mandatory reason; releases any reserved inventory")
    public ResponseEntity<ClaimResponse> rejectClaim(
            @PathVariable UUID id,
            @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminClaimService.rejectClaim(id, request.getReason(), principal.getId()));
    }

    @PostMapping("/{id}/arrange-handover")
    @Operation(summary = "Arrange medicine handover", description = "Transition claim to HANDOVER_ARRANGED and record instructions for donor and patient")
    public ResponseEntity<ClaimResponse> arrangeHandover(
            @PathVariable UUID id,
            @Valid @RequestBody ArrangeHandoverRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminClaimService.arrangeHandover(id, request.getHandoverNote(), principal.getId()));
    }

    @PostMapping("/{id}/request-doctor-confirmation")
    @Operation(summary = "Request doctor confirmation for claim", description = "Route a claim (e.g. Class D medicine) to a verified doctor for clinical review")
    public ResponseEntity<DoctorConfirmationResponse> requestDoctorConfirmation(
            @PathVariable UUID id,
            @Valid @RequestBody RequestDoctorConfirmationRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminClaimService.requestDoctorConfirmation(id, request.getDoctorId(), request.getNote(), principal.getId()));
    }
}
