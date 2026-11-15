package com.capsule.controller;

import com.capsule.dto.CancelClaimRequest;
import com.capsule.dto.ClaimResponse;
import com.capsule.dto.CreateClaimRequest;
import com.capsule.dto.PageResponse;
import com.capsule.dto.ReportIssueRequest;
import com.capsule.security.UserPrincipal;
import com.capsule.service.ClaimService;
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

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/patient/claims")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PATIENT')")
@Tag(name = "Patient Claims", description = "Endpoints for patients to claim medicine listings, track statuses, confirm receipt, and report issues")
public class PatientClaimController {

    private final ClaimService claimService;

    @PostMapping
    @Operation(summary = "Submit a medicine claim", description = "Create a new claim against an available listing for an approved prescription item")
    public ResponseEntity<ClaimResponse> createClaim(
            @Valid @RequestBody CreateClaimRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        ClaimResponse response = claimService.createClaim(request, principal.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @Operation(summary = "List my claims", description = "Retrieve paginated list of claims submitted by the current patient")
    public ResponseEntity<PageResponse<ClaimResponse>> getMyClaims(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(claimService.getPatientClaims(principal.getId(), pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get claim details", description = "Retrieve full details for a specific claim owned by the patient")
    public ResponseEntity<ClaimResponse> getClaimById(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(claimService.getPatientClaimById(id, principal.getId()));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel a claim", description = "Cancel a pending or approved claim before handover completion")
    public ResponseEntity<ClaimResponse> cancelClaim(
            @PathVariable UUID id,
            @RequestBody(required = false) CancelClaimRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        String reason = (request != null) ? request.getReason() : null;
        return ResponseEntity.ok(claimService.cancelClaim(id, principal.getId(), reason));
    }
}
