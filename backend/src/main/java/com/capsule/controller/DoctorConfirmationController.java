package com.capsule.controller;

import com.capsule.domain.DoctorConfirmationStatus;
import com.capsule.dto.DoctorConfirmationResponse;
import com.capsule.dto.DoctorDecisionRequest;
import com.capsule.dto.PageResponse;
import com.capsule.security.UserPrincipal;
import com.capsule.service.DoctorConfirmationService;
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
@RequestMapping("/api/v1/doctor/confirmations")
@RequiredArgsConstructor
@PreAuthorize("hasRole('DOCTOR')")
@Tag(name = "Doctor Confirmations", description = "Endpoints for doctors to view and confirm or reject medical confirmation requests")
public class DoctorConfirmationController {

    private final DoctorConfirmationService doctorConfirmationService;

    @GetMapping("/pending")
    @Operation(summary = "Get pending confirmations", description = "Retrieve paginated list of pending confirmation requests assigned to the authenticated doctor")
    public ResponseEntity<PageResponse<DoctorConfirmationResponse>> getPendingConfirmations(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(doctorConfirmationService.getPendingConfirmations(principal.getId(), pageable));
    }

    @GetMapping
    @Operation(summary = "List confirmations", description = "Retrieve paginated list of all confirmation requests assigned to the authenticated doctor")
    public ResponseEntity<PageResponse<DoctorConfirmationResponse>> getConfirmations(
            @RequestParam(required = false) DoctorConfirmationStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(doctorConfirmationService.getConfirmations(principal.getId(), status, pageable));
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Confirm request", description = "Confirm medical validity of the requested prescription or claim")
    public ResponseEntity<DoctorConfirmationResponse> confirm(
            @PathVariable UUID id,
            @RequestBody(required = false) DoctorDecisionRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        String note = request != null ? request.getNote() : null;
        return ResponseEntity.ok(doctorConfirmationService.confirm(id, note, principal.getId()));
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Reject request", description = "Reject confirmation request with an explanatory note")
    public ResponseEntity<DoctorConfirmationResponse> reject(
            @PathVariable UUID id,
            @RequestBody(required = false) DoctorDecisionRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        String note = request != null ? request.getNote() : null;
        return ResponseEntity.ok(doctorConfirmationService.reject(id, note, principal.getId()));
    }
}
