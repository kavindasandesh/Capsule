package com.capsule.controller;

import com.capsule.domain.ListingStatus;
import com.capsule.dto.CreateListingRequest;
import com.capsule.dto.ListingResponse;
import com.capsule.dto.PageResponse;
import com.capsule.dto.UpdateListingRequest;
import com.capsule.security.UserPrincipal;
import com.capsule.service.ListingService;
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
@RequestMapping("/api/v1/donor/listings")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('DONOR', 'PATIENT')")
@Tag(name = "Donor Listings", description = "Endpoints for donors and verified patients to create and manage medicine listings")
public class DonorListingController {

    private final ListingService listingService;

    @PostMapping
    @Operation(summary = "Create medicine listing", description = "Submit a new medicine listing with photos and handling-class verification")
    public ResponseEntity<ListingResponse> createListing(
            @Valid @RequestBody CreateListingRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(listingService.createListing(request, principal.getId()));
    }

    @GetMapping
    @Operation(summary = "Get my listings", description = "Retrieve paginated listings created by the authenticated donor")
    public ResponseEntity<PageResponse<ListingResponse>> getMyListings(
            @RequestParam(required = false) ListingStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(listingService.getDonorListings(principal.getId(), status, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get my listing detail", description = "Retrieve detailed information of a specific listing owned by the authenticated donor")
    public ResponseEntity<ListingResponse> getListingById(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(listingService.getDonorListingById(id, principal.getId()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update listing", description = "Update non-critical details (price note, packaging, storage note) of a PENDING or APPROVED listing")
    public ResponseEntity<ListingResponse> updateListing(
            @PathVariable UUID id,
            @RequestBody UpdateListingRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(listingService.updateListing(id, request, principal.getId()));
    }

    @PostMapping("/{id}/withdraw")
    @Operation(summary = "Withdraw listing", description = "Withdraw listing. Refused with 409 if active claims have reserved quantity")
    public ResponseEntity<ListingResponse> withdrawListing(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(listingService.withdrawListing(id, principal.getId()));
    }
}
