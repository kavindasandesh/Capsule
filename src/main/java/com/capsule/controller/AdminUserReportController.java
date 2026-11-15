package com.capsule.controller;

import com.capsule.domain.ReportStatus;
import com.capsule.domain.ReportType;
import com.capsule.dto.AdminReportResponse;
import com.capsule.dto.PageResponse;
import com.capsule.dto.ResolveReportRequest;
import com.capsule.security.UserPrincipal;
import com.capsule.service.UserReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/user-reports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin User Reports", description = "Endpoints for administrators to review and resolve user reports")
public class AdminUserReportController {

    private final UserReportService userReportService;

    @GetMapping
    @Operation(summary = "List user reports", description = "Retrieve paginated list of user reports filterable by status and type (OPEN first, then oldest)")
    public ResponseEntity<PageResponse<AdminReportResponse>> getReports(
            @RequestParam(required = false) ReportStatus status,
            @RequestParam(required = false) ReportType type,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(userReportService.getAdminReports(status, type, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get report detail", description = "Retrieve comprehensive details for a user report including parties and context")
    public ResponseEntity<AdminReportResponse> getReportDetail(@PathVariable UUID id) {
        return ResponseEntity.ok(userReportService.getAdminReportDetail(id));
    }

    @PostMapping(value = {"/{id}/review", "/{id}/start-review"})
    @Operation(summary = "Start review of report", description = "Transition report from OPEN to REVIEWED status")
    public ResponseEntity<AdminReportResponse> startReview(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(userReportService.startReview(id, principal.getId()));
    }

    @PostMapping("/{id}/resolve")
    @Operation(summary = "Resolve report", description = "Resolve a report with actions: DISMISS, RESOLVE_NO_ACTION, BLOCK_USER, or REJECT_LISTING")
    public ResponseEntity<AdminReportResponse> resolveReport(
            @PathVariable UUID id,
            @Valid @RequestBody ResolveReportRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(userReportService.resolveReport(id, request, principal.getId()));
    }
}
