package com.capsule.controller;

import com.capsule.dto.ClaimResponse;
import com.capsule.dto.ReportIssueRequest;
import com.capsule.security.UserPrincipal;
import com.capsule.service.ClaimService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/claims")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
@Tag(name = "Claims Common Handover", description = "Endpoints for patients and donors to confirm handover and report issues on active claims")
public class ClaimController {

    private final ClaimService claimService;

    @PostMapping("/{id}/confirm-handover")
    @Operation(summary = "Confirm handover (patient or donor)", description = "Either party confirms physical handover; completes claim when both have confirmed")
    public ResponseEntity<ClaimResponse> confirmHandover(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(claimService.confirmHandoverByParty(id, principal.getId()));
    }

    @PostMapping("/{id}/report-issue")
    @Operation(summary = "Report issue (patient or donor)", description = "Report an issue encountered with an approved or arranged claim")
    public ResponseEntity<ClaimResponse> reportIssue(
            @PathVariable UUID id,
            @Valid @RequestBody ReportIssueRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(claimService.reportIssue(id, request.getReason(), principal.getId()));
    }
}
