package com.capsule.controller;

import com.capsule.domain.ListingStatus;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import com.capsule.dto.*;
import com.capsule.security.UserPrincipal;
import com.capsule.service.AdminVerificationService;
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
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Verification & Queues", description = "Endpoints for administrator verification of users, prescriptions, listings, and audit trails")
public class AdminVerificationController {

    private final AdminVerificationService adminService;

    // ==========================================
    // USER VERIFICATION QUEUE
    // ==========================================

    @GetMapping("/users/pending")
    @Operation(summary = "Get pending users queue", description = "Retrieve paginated list of users pending administrative verification")
    public ResponseEntity<PageResponse<UserAdminResponse>> getPendingUsers(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(adminService.getPendingUsers(pageable));
    }

    @GetMapping("/users")
    @Operation(summary = "List users", description = "Retrieve paginated list of users filterable by verification status and role")
    public ResponseEntity<PageResponse<UserAdminResponse>> getUsers(
            @RequestParam(required = false) VerificationStatus status,
            @RequestParam(required = false) UserRole role,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(adminService.getUsers(status, role, pageable));
    }

    @GetMapping("/users/{id}")
    @Operation(summary = "Get user details", description = "Retrieve comprehensive user administrative details")
    public ResponseEntity<UserAdminResponse> getUserDetail(@PathVariable UUID id) {
        return ResponseEntity.ok(adminService.getUserDetail(id));
    }

    @GetMapping("/users/{id}/files")
    @Operation(summary = "Get user verification files", description = "Retrieve list of verification files uploaded by user")
    public ResponseEntity<java.util.List<FileUploadResponse>> getUserFiles(@PathVariable UUID id) {
        return ResponseEntity.ok(adminService.getUserFiles(id));
    }

    @PostMapping("/users/{id}/approve")
    @Operation(summary = "Approve user", description = "Approve a user registration; automatically audits the action")
    public ResponseEntity<UserAdminResponse> approveUser(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminService.approveUser(id, principal.getId()));
    }

    @PostMapping("/users/{id}/reject")
    @Operation(summary = "Reject user", description = "Reject a user registration with a mandatory reason; automatically audits the action")
    public ResponseEntity<UserAdminResponse> rejectUser(
            @PathVariable UUID id,
            @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminService.rejectUser(id, request.getReason(), principal.getId()));
    }

    @PostMapping("/users/{id}/block")
    @Operation(summary = "Block user", description = "Block a user account and immediately revoke all active refresh tokens")
    public ResponseEntity<UserAdminResponse> blockUser(
            @PathVariable UUID id,
            @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminService.blockUser(id, request.getReason(), principal.getId()));
    }

    @PostMapping("/users/{id}/unblock")
    @Operation(summary = "Unblock user", description = "Unblock a previously blocked user account")
    public ResponseEntity<UserAdminResponse> unblockUser(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminService.unblockUser(id, principal.getId()));
    }

    // ==========================================
    // PRESCRIPTION VERIFICATION QUEUE
    // ==========================================

    @GetMapping("/prescriptions/pending")
    @Operation(summary = "Get pending prescriptions queue", description = "Retrieve paginated list of prescriptions awaiting verification")
    public ResponseEntity<PageResponse<PrescriptionResponse>> getPendingPrescriptions(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(adminService.getPendingPrescriptions(pageable));
    }

    @GetMapping("/prescriptions")
    @Operation(summary = "List prescriptions", description = "Retrieve paginated list of prescriptions filterable by status")
    public ResponseEntity<PageResponse<PrescriptionResponse>> getPrescriptions(
            @RequestParam(required = false) String status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(adminService.getPrescriptions(status, pageable));
    }

    @GetMapping("/prescriptions/{id}")
    @Operation(summary = "Get prescription details", description = "Retrieve full prescription details including items and file references")
    public ResponseEntity<PrescriptionResponse> getPrescriptionDetail(@PathVariable UUID id) {
        return ResponseEntity.ok(adminService.getPrescriptionDetail(id));
    }

    @PostMapping("/prescriptions/{id}/approve")
    @Operation(summary = "Approve prescription", description = "Approve a pending prescription; automatically audits the action")
    public ResponseEntity<PrescriptionResponse> approvePrescription(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminService.approvePrescription(id, principal.getId()));
    }

    @PostMapping("/prescriptions/{id}/reject")
    @Operation(summary = "Reject prescription", description = "Reject a pending prescription with a mandatory reason; automatically audits the action")
    public ResponseEntity<PrescriptionResponse> rejectPrescription(
            @PathVariable UUID id,
            @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminService.rejectPrescription(id, request.getReason(), principal.getId()));
    }

    @PostMapping("/prescriptions/{id}/request-doctor-confirmation")
    @Operation(summary = "Request doctor confirmation", description = "Dispatch prescription verification request to a designated doctor")
    public ResponseEntity<DoctorConfirmationResponse> requestDoctorConfirmation(
            @PathVariable UUID id,
            @Valid @RequestBody RequestDoctorConfirmationRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminService.requestDoctorConfirmation(id, request.getDoctorId(), request.getNote(), principal.getId()));
    }

    // ==========================================
    // LISTING VERIFICATION QUEUE
    // ==========================================

    @GetMapping("/listings/pending")
    @Operation(summary = "Get pending listings queue", description = "Retrieve paginated list of listings awaiting verification")
    public ResponseEntity<PageResponse<ListingResponse>> getPendingListings(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(adminService.getPendingListings(pageable));
    }

    @GetMapping("/listings")
    @Operation(summary = "List listings", description = "Retrieve paginated list of listings filterable by status")
    public ResponseEntity<PageResponse<ListingResponse>> getListings(
            @RequestParam(required = false) ListingStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(adminService.getListings(status, pageable));
    }

    @GetMapping("/listings/{id}")
    @Operation(summary = "Get listing details", description = "Retrieve detailed listing information including photos and catalog attributes")
    public ResponseEntity<ListingResponse> getListingDetail(@PathVariable UUID id) {
        return ResponseEntity.ok(adminService.getListingDetail(id));
    }

    @PostMapping("/listings/{id}/verify-special-risk")
    @Operation(summary = "Verify special-risk (Class D)", description = "Set special-risk verified flag required before Class D listing approval")
    public ResponseEntity<ListingResponse> verifySpecialRisk(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminService.verifySpecialRisk(id, principal.getId()));
    }

    @PostMapping("/listings/{id}/approve")
    @Operation(summary = "Approve listing", description = "Approve a listing. Class D listings require prior special-risk verification")
    public ResponseEntity<ListingResponse> approveListing(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminService.approveListing(id, principal.getId()));
    }

    @PostMapping("/listings/{id}/reject")
    @Operation(summary = "Reject listing", description = "Reject a listing with a mandatory reason; automatically audits the action")
    public ResponseEntity<ListingResponse> rejectListing(
            @PathVariable UUID id,
            @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminService.rejectListing(id, request.getReason(), principal.getId()));
    }

    // ==========================================
    // AUDIT LOGS QUERY
    // ==========================================

    @GetMapping("/audit-logs")
    @Operation(summary = "Query audit logs", description = "Retrieve paginated audit logs filterable by adminId, action, entityType, entityId")
    public ResponseEntity<PageResponse<AuditLogResponse>> getAuditLogs(
            @RequestParam(required = false) UUID adminId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) UUID entityId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(adminService.getAuditLogs(adminId, action, entityType, entityId, pageable));
    }
}
