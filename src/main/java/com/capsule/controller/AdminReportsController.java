package com.capsule.controller;

import com.capsule.dto.*;
import com.capsule.service.AdminReportsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/admin/reports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Summary Reports", description = "Endpoints for administrators to generate system-wide aggregate summary reports")
public class AdminReportsController {

    private final AdminReportsService adminReportsService;

    @GetMapping(value = {"/verifications-summary", "/verifications"})
    @Operation(summary = "Verifications summary report", description = "Aggregate statistics on users, prescriptions, and listings verifications")
    public ResponseEntity<VerificationsSummaryReport> getVerificationsSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo) {
        return ResponseEntity.ok(adminReportsService.getVerificationsSummary(dateFrom, dateTo));
    }

    @GetMapping(value = {"/listings-summary", "/listings"})
    @Operation(summary = "Listings summary report", description = "Aggregate statistics on medicine listings status, handling classes, and upcoming expiries")
    public ResponseEntity<ListingsSummaryReport> getListingsSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo) {
        return ResponseEntity.ok(adminReportsService.getListingsSummary(dateFrom, dateTo));
    }

    @GetMapping(value = {"/handovers-summary", "/handovers"})
    @Operation(summary = "Handovers summary report", description = "Aggregate statistics on medicine claims, completed handovers, categories, and stuck claims")
    public ResponseEntity<HandoversSummaryReport> getHandoversSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo) {
        return ResponseEntity.ok(adminReportsService.getHandoversSummary(dateFrom, dateTo));
    }

    @GetMapping(value = {"/user-reports-summary", "/user-reports"})
    @Operation(summary = "User reports summary report", description = "Aggregate statistics on suspicious user/listing reports and resolution performance")
    public ResponseEntity<UserReportsSummaryReport> getUserReportsSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo) {
        return ResponseEntity.ok(adminReportsService.getUserReportsSummary(dateFrom, dateTo));
    }
}
