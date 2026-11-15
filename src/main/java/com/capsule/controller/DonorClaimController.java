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
@RequestMapping("/api/v1/donor")
@RequiredArgsConstructor
@PreAuthorize("hasRole('DONOR')")
@Tag(name = "Donor Requests & Claims", description = "Endpoints for donors to review claim requests against their listings with patient privacy protection and confirm handovers")
public class DonorClaimController {

    private final ClaimService claimService;

    @GetMapping("/requests")
    @Operation(summary = "Get incoming claim requests", description = "Retrieve incoming requests on donor's listings (urgent first, patient masked as alias only)")
    public ResponseEntity<PageResponse<DonorClaimResponse>> getDonorRequests(
            @PageableDefault(size = 20) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(claimService.getDonorRequests(principal.getId(), pageable));
    }

    @GetMapping("/claims")
    @Operation(summary = "List claims on my listings", description = "Retrieve claims made on donor's listings with patient identity masked (public alias only)")
    public ResponseEntity<PageResponse<DonorClaimResponse>> getDonorClaims(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(claimService.getDonorClaims(principal.getId(), pageable));
    }

    @GetMapping("/claims/{id}")
    @Operation(summary = "Get claim detail", description = "Retrieve claim detail with patient identity masked")
    public ResponseEntity<DonorClaimResponse> getDonorClaimById(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(claimService.getDonorClaimById(id, principal.getId()));
    }
}
