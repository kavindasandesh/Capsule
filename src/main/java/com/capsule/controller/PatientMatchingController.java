package com.capsule.controller;

import com.capsule.dto.MatchedListingResponse;
import com.capsule.security.UserPrincipal;
import com.capsule.service.MatchingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/patient")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PATIENT')")
@Tag(name = "Patient Smart Matching", description = "Endpoints for finding and ranking available medicine listing matches for verified patient prescriptions")
public class PatientMatchingController {

    private final MatchingService matchingService;

    @GetMapping("/prescriptions/{prescriptionId}/items/{itemId}/matches")
    @Operation(summary = "Find matches for prescription item",
               description = "Find and rank available donor listings matching the specified prescription item by coverage, distance, and expiry date")
    public ResponseEntity<List<MatchedListingResponse>> getMatchesForItem(
            @PathVariable UUID prescriptionId,
            @PathVariable UUID itemId,
            @AuthenticationPrincipal UserPrincipal principal) {
        List<MatchedListingResponse> matches = matchingService.findMatchesForPrescriptionItem(
                prescriptionId, itemId, principal.getId());
        return ResponseEntity.ok(matches);
    }
}
