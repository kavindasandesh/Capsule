package com.capsule.controller;

import com.capsule.domain.DosageForm;
import com.capsule.domain.VerificationStatus;
import com.capsule.dto.MatchedListingResponse;
import com.capsule.dto.PageResponse;
import com.capsule.exception.ForbiddenException;
import com.capsule.security.UserPrincipal;
import com.capsule.service.MatchingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@RequestMapping("/api/v1/listings")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('PATIENT', 'DONOR')")
@Tag(name = "Public Listings Search", description = "Public search endpoints for approved patients and donors to explore available medicine listings")
public class PublicListingController {

    private final MatchingService matchingService;

    @GetMapping("/search")
    @Operation(summary = "Search available medicine listings", description = "Search active approved listings with privacy masking on donor details")
    public ResponseEntity<PageResponse<MatchedListingResponse>> searchListings(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID catalogId,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) DosageForm dosageForm,
            @RequestParam(required = false) String district,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal) {

        if (principal.isBlocked() || principal.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new ForbiddenException("Only approved, active accounts can search listings");
        }

        return ResponseEntity.ok(matchingService.searchPublicListings(q, catalogId, category, dosageForm, district, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get public listing details", description = "Retrieve an active approved listing by ID with privacy masking on donor details")
    public ResponseEntity<MatchedListingResponse> getPublicListing(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {

        if (principal.isBlocked() || principal.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new ForbiddenException("Only approved, active accounts can view listings");
        }

        return ResponseEntity.ok(matchingService.getPublicListingById(id));
    }
}
