package com.capsule.controller;

import com.capsule.dto.CreateReportRequest;
import com.capsule.dto.PageResponse;
import com.capsule.dto.UserReportResponse;
import com.capsule.security.UserPrincipal;
import com.capsule.service.UserReportService;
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

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
@Tag(name = "User Reports", description = "Endpoints for reporting suspicious listings or counterparties")
public class UserReportController {

    private final UserReportService userReportService;

    @PostMapping
    @Operation(summary = "Submit a user report", description = "Report a suspicious medicine listing or counterparty in a claim")
    public ResponseEntity<UserReportResponse> createReport(
            @Valid @RequestBody CreateReportRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        UserReportResponse response = userReportService.createReport(request, principal.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/mine")
    @Operation(summary = "List own reports", description = "Retrieve reports submitted by the authenticated user with status only")
    public ResponseEntity<PageResponse<UserReportResponse>> getMyReports(
            @AuthenticationPrincipal UserPrincipal principal,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(userReportService.getMine(principal.getId(), pageable));
    }
}
