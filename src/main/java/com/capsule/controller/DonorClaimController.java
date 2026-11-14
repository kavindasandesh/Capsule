package com.capsule.controller;

import com.capsule.dto.ClaimResponse;
import com.capsule.dto.DonorClaimResponse;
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
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/donor/claims")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('DONOR', 'PATIENT')")
@Tag(name = "Donor Claims", description = "Endpoints for donors to review claim requests against their listings with patient privacy protection and confirm handovers")
public class DonorClaimController {

    private final ClaimService claimService;

    @GetMapping
    @Operation(summary = "List claims on my listings", description = "Retrieve claims made on donor's listings with patient identity masked (public alias only)")
    public ResponseEntity<PageResponse<DonorClaimResponse>> getDonorClaims(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(claimService.getDonorClaims(principal.getId(), pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get claim detail", description = "Retrieve claim detail with patient identity masked")
    public ResponseEntity<DonorClaimResponse> getDonorClaimById(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(claimService.getDonorClaimById(id, principal.getId()));
    }

    @PostMapping("/{id}/confirm-handover")
    @Operation(summary = "Confirm medicine handover", description = "Donor confirms physical handover of the medicine to patient")
    public ResponseEntity<DonorClaimResponse> confirmHandover(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(claimService.confirmHandover(id, principal.getId()));
    }

    @PostMapping("/{id}/report-issue")
    @Operation(summary = "Report a handover issue", description = "Donor reports an issue encountered during handover")
    public ResponseEntity<ClaimResponse> reportIssue(
            @PathVariable UUID id,
            @Valid @RequestBody ReportIssueRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(claimService.reportIssue(id, request.getIssueNote(), principal.getUser()));
    }
}
