package com.capsule.service;

import com.capsule.domain.*;
import com.capsule.dto.ClaimResponse;
import com.capsule.dto.DoctorConfirmationResponse;
import com.capsule.dto.PageResponse;
import com.capsule.exception.BadRequestException;
import com.capsule.exception.ConflictException;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.ClaimRepository;
import com.capsule.repository.DoctorConfirmationRepository;
import com.capsule.repository.ListingRepository;
import com.capsule.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminClaimService {

    @Value("${capsule.listing.handover-buffer-days:${capsule.matching.handover-buffer-days:14}}")
    private int handoverBufferDays;

    private final ClaimRepository claimRepository;
    private final ListingRepository listingRepository;
    private final UserRepository userRepository;
    private final DoctorConfirmationRepository doctorConfirmationRepository;
    private final NotificationService notificationService;
    private final ClaimService claimService;
    private final DoctorConfirmationService doctorConfirmationService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public PageResponse<ClaimResponse> getPendingClaims(Pageable pageable) {
        Page<Claim> page = claimRepository.findPendingClaimsUrgentFirst(pageable);
        return PageResponse.of(page.map(claimService::mapToResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<ClaimResponse> getClaims(ClaimStatus status, Boolean urgent, Pageable pageable) {
        Page<Claim> page = claimRepository.findAdminClaimsFilterable(status, urgent, pageable);
        return PageResponse.of(page.map(claimService::mapToResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<ClaimResponse> getClaims(ClaimStatus status, Pageable pageable) {
        return getClaims(status, null, pageable);
    }

    @Transactional(readOnly = true)
    public ClaimResponse getClaimDetail(UUID claimId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));
        ClaimResponse response = claimService.mapToResponse(claim);

        // Populate doctor confirmation status if exists
        doctorConfirmationRepository.findByTargetTypeAndTargetId(DoctorConfirmationTargetType.CLAIM, claimId)
                .stream().findFirst().ifPresent(dc -> response.setDoctorConfirmationStatus(dc.getStatus().name()));

        return response;
    }

    @Transactional
    public ClaimResponse approveClaim(UUID claimId, String decisionReason, UUID adminId) {
        Claim claim = claimRepository.findByIdWithPessimisticLock(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (claim.getStatus() != ClaimStatus.REQUESTED) {
            throw new BadRequestException("Claim is not in REQUESTED status: " + claim.getStatus());
        }

        // Lock listing with PESSIMISTIC_WRITE
        Listing listing = listingRepository.findByIdWithPessimisticLock(claim.getListing().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + claim.getListing().getId()));

        // Check listing is still APPROVED and unexpired beyond buffer
        if (listing.getStatus() != ListingStatus.APPROVED) {
            throw new BadRequestException("Listing is no longer approved (current: " + listing.getStatus() + ")");
        }
        LocalDate minExpiry = LocalDate.now().plusDays(handoverBufferDays);
        if (!listing.getExpiryDate().isAfter(minExpiry)) {
            throw new BadRequestException("Listing expiry date does not meet minimum handover buffer");
        }

        // Check donor and patient still APPROVED and not blocked
        User donor = listing.getDonor();
        if (donor.isBlocked() || donor.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new BadRequestException("Donor is no longer approved or is currently blocked");
        }

        User patient = claim.getPatient();
        if (patient.isBlocked() || patient.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new BadRequestException("Patient is no longer approved or is currently blocked");
        }

        // Check prescription still APPROVED and unexpired
        Prescription prescription = claim.getPrescriptionItem().getPrescription();
        if (!"APPROVED".equalsIgnoreCase(prescription.getStatus())) {
            throw new BadRequestException("Prescription is not APPROVED: " + prescription.getStatus());
        }
        if (prescription.getValidUntil().isBefore(LocalDate.now())) {
            throw new BadRequestException("Prescription has expired on: " + prescription.getValidUntil());
        }

        // Check quantityRequested <= current unreserved
        if (listing.getQuantityAvailable() < claim.getQuantityRequested()) {
            throw new ConflictException("Insufficient available quantity on listing: needed " +
                    claim.getQuantityRequested() + ", available " + listing.getQuantityAvailable());
        }

        // Remaining need excluding this claim still covers it
        int claimedExcludingThis = claimRepository.sumClaimedQuantityByPrescriptionItemExcludingClaim(
                claim.getPrescriptionItem().getId(), claim.getId(), ClaimService.COUNTING_STATUSES);
        int remainingNeed = claim.getPrescriptionItem().getQuantity() - claimedExcludingThis;
        if (remainingNeed < claim.getQuantityRequested()) {
            throw new ConflictException("Claim quantity exceeds remaining needed quantity on prescription item");
        }

        // For Class D medicines: CONFIRMED doctor confirmation required; PENDING blocks with 409
        if ("D".equalsIgnoreCase(listing.getCatalog().getHandlingClass())) {
            boolean hasPending = doctorConfirmationRepository.existsByTargetTypeAndTargetIdAndStatus(
                    DoctorConfirmationTargetType.CLAIM, claim.getId(), DoctorConfirmationStatus.PENDING);
            if (hasPending) {
                throw new ConflictException("A doctor confirmation is currently PENDING for this Class D claim");
            }

            boolean hasConfirmed = doctorConfirmationRepository.existsByTargetTypeAndTargetIdAndStatus(
                    DoctorConfirmationTargetType.CLAIM, claim.getId(), DoctorConfirmationStatus.CONFIRMED);
            if (!hasConfirmed) {
                throw new BadRequestException("Class D claim requires a CONFIRMED doctor confirmation before approval");
            }
        }

        // Reserve quantity on listing
        listing.setQuantityReserved(listing.getQuantityReserved() + claim.getQuantityRequested());
        if (listing.getQuantityAvailable() == 0) {
            listing.setStatus(ListingStatus.RESERVED);
        }
        listingRepository.save(listing);

        claim.setStatus(ClaimStatus.ADMIN_APPROVED);
        claim.setAdminId(adminId);
        claim.setDecisionReason(decisionReason);
        Claim saved = claimRepository.save(claim);

        // Record audit inside the same transaction
        recordAudit(adminId, "CLAIM_APPROVE", "claims", claimId, decisionReason,
                Map.of("listingId", listing.getId(), "patientId", patient.getId()));

        // Notifications in same transaction
        notificationService.create(
                patient.getId(),
                "CLAIM_APPROVED",
                "Claim Approved",
                "Your request for " + listing.getCatalog().getDisplayName() + " has been approved by an administrator.",
                saved.getId()
        );

        notificationService.create(
                donor.getId(),
                "CLAIM_APPROVED",
                "Claim Approved for Handover",
                "Administrative approval granted for claim by patient " + patient.getPublicAlias() +
                        ". Handover will be arranged shortly.",
                saved.getId()
        );

        log.info("Claim APPROVED: id={} by admin={}, reserved={}", claimId, adminId, claim.getQuantityRequested());
        return claimService.mapToResponse(saved);
    }

    @Transactional
    public ClaimResponse rejectClaim(UUID claimId, String reason, UUID adminId) {
        if (reason == null || reason.trim().isBlank()) {
            throw new BadRequestException("Rejection reason cannot be blank");
        }

        Claim claim = claimRepository.findByIdWithPessimisticLock(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (claim.getStatus() != ClaimStatus.REQUESTED) {
            throw new BadRequestException("Only REQUESTED claims can be rejected (current: " + claim.getStatus() + ")");
        }

        claim.setStatus(ClaimStatus.ADMIN_REJECTED);
        claim.setDecisionReason(reason.trim());
        claim.setAdminId(adminId);
        Claim saved = claimRepository.save(claim);

        recordAudit(adminId, "CLAIM_REJECT", "claims", claimId, reason.trim(), null);

        notificationService.create(
                claim.getPatient().getId(),
                "CLAIM_REJECTED",
                "Claim Request Rejected",
                "Your request for " + claim.getListing().getCatalog().getDisplayName() + " was not approved: " + reason.trim(),
                saved.getId()
        );

        notificationService.create(
                claim.getListing().getDonor().getId(),
                "CLAIM_REJECTED",
                "Claim Request Rejected",
                "Request from patient " + claim.getPatient().getPublicAlias() + " was rejected by administrator.",
                saved.getId()
        );

        log.info("Claim REJECTED: id={} by admin={}, reason={}", claimId, adminId, reason);
        return claimService.mapToResponse(saved);
    }

    @Transactional
    public ClaimResponse arrangeHandover(UUID claimId, String handoverNote, UUID adminId) {
        if (handoverNote == null || handoverNote.trim().isBlank()) {
            throw new BadRequestException("Handover note cannot be blank");
        }

        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (claim.getStatus() != ClaimStatus.ADMIN_APPROVED) {
            throw new BadRequestException("Handover can only be arranged for ADMIN_APPROVED claims (current: " + claim.getStatus() + ")");
        }

        claim.setStatus(ClaimStatus.HANDOVER_ARRANGED);
        claim.setHandoverNote(handoverNote.trim());
        claim.setHandoverArrangedAt(Instant.now());
        claim.setAdminId(adminId);
        Claim saved = claimRepository.save(claim);

        recordAudit(adminId, "CLAIM_ARRANGE_HANDOVER", "claims", claimId, handoverNote.trim(), null);

        notificationService.create(
                claim.getPatient().getId(),
                "HANDOVER_ARRANGED",
                "Handover Arranged",
                "Handover instructions for your claim: " + handoverNote.trim(),
                claim.getId()
        );

        notificationService.create(
                claim.getListing().getDonor().getId(),
                "HANDOVER_ARRANGED",
                "Handover Arranged",
                "Handover instructions for patient " + claim.getPatient().getPublicAlias() + ": " + handoverNote.trim(),
                claim.getId()
        );

        log.info("Handover ARRANGED for claim {} by admin {}", claimId, adminId);
        return claimService.mapToResponse(saved);
    }

    @Transactional
    public ClaimResponse resolveIssue(UUID claimId, String action, String reason, UUID adminId) {
        if (reason == null || reason.trim().isBlank()) {
            throw new BadRequestException("Reason is required");
        }

        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (claim.getStatus() != ClaimStatus.ISSUE_REPORTED) {
            throw new BadRequestException("Issues can only be resolved for ISSUE_REPORTED claims (current: " + claim.getStatus() + ")");
        }

        if ("CANCEL".equalsIgnoreCase(action)) {
            Listing listing = listingRepository.findByIdWithPessimisticLock(claim.getListing().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + claim.getListing().getId()));

            listing.setQuantityReserved(listing.getQuantityReserved() - claim.getQuantityRequested());
            boolean isExpired = !listing.getExpiryDate().isAfter(LocalDate.now());
            if (isExpired && listing.getQuantityReserved() == 0) {
                listing.setStatus(ListingStatus.EXPIRED);
            } else if (listing.getStatus() == ListingStatus.RESERVED &&
                    listing.getQuantityAvailable() > 0 &&
                    !isExpired) {
                listing.setStatus(ListingStatus.APPROVED);
            }
            listingRepository.save(listing);

            claim.setStatus(ClaimStatus.CANCELLED);
            claim.setCancelReason(reason.trim());
            claim.setCancelledBy(adminId);
            claim.setCancelledAt(Instant.now());

            Claim saved = claimRepository.save(claim);

            recordAudit(adminId, "CLAIM_RESOLVE_ISSUE_CANCEL", "claims", claimId, reason.trim(), null);

            notificationService.create(
                    claim.getPatient().getId(),
                    "CLAIM_ISSUE_RESOLVED",
                    "Claim Cancelled Following Issue",
                    "Your claim has been cancelled by an administrator: " + reason.trim(),
                    saved.getId()
            );

            notificationService.create(
                    claim.getListing().getDonor().getId(),
                    "CLAIM_ISSUE_RESOLVED",
                    "Claim Cancelled Following Issue",
                    "Claim by patient " + claim.getPatient().getPublicAlias() + " has been cancelled: " + reason.trim(),
                    saved.getId()
            );

            return claimService.mapToResponse(saved);

        } else if ("RESUME".equalsIgnoreCase(action)) {
            ClaimStatus resumedStatus = claim.getHandoverArrangedAt() != null
                    ? ClaimStatus.HANDOVER_ARRANGED
                    : ClaimStatus.ADMIN_APPROVED;
            claim.setStatus(resumedStatus);
            Claim saved = claimRepository.save(claim);

            recordAudit(adminId, "CLAIM_RESOLVE_ISSUE_RESUME", "claims", claimId, reason.trim(), null);

            notificationService.create(
                    claim.getPatient().getId(),
                    "CLAIM_ISSUE_RESOLVED",
                    "Handover Resumed",
                    "The issue has been resolved by an administrator and handover is resumed: " + reason.trim(),
                    saved.getId()
            );

            notificationService.create(
                    claim.getListing().getDonor().getId(),
                    "CLAIM_ISSUE_RESOLVED",
                    "Handover Resumed",
                    "The issue for claim by patient " + claim.getPatient().getPublicAlias() +
                            " has been resolved and handover is resumed: " + reason.trim(),
                    saved.getId()
            );

            return claimService.mapToResponse(saved);

        } else {
            throw new BadRequestException("Invalid action: " + action + ". Must be CANCEL or RESUME");
        }
    }

    @Transactional
    public DoctorConfirmationResponse requestDoctorConfirmation(UUID claimId, UUID doctorId, String note, UUID adminId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        User doctor = userRepository.findById(doctorId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor not found: " + doctorId));

        if (doctor.getRole() != UserRole.DOCTOR || doctor.getVerificationStatus() != VerificationStatus.APPROVED || doctor.isBlocked()) {
            throw new BadRequestException("Target user is not an active approved DOCTOR");
        }

        boolean duplicatePending = doctorConfirmationRepository.existsByTargetTypeAndTargetIdAndDoctorIdAndStatus(
                DoctorConfirmationTargetType.CLAIM,
                claim.getId(),
                doctor.getId(),
                DoctorConfirmationStatus.PENDING
        );
        if (duplicatePending) {
            throw new ConflictException("A pending confirmation request already exists for this claim and doctor");
        }

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin not found: " + adminId));

        DoctorConfirmation confirmation = DoctorConfirmation.builder()
                .targetType(DoctorConfirmationTargetType.CLAIM)
                .targetId(claim.getId())
                .requestedBy(admin)
                .doctor(doctor)
                .status(DoctorConfirmationStatus.PENDING)
                .note(note)
                .build();

        DoctorConfirmation saved = doctorConfirmationRepository.save(confirmation);

        recordAudit(adminId, "CLAIM_REQUEST_DOCTOR_CONFIRMATION", "claims", claimId, note, Map.of("doctorId", doctorId));

        notificationService.create(
                doctorId,
                "CONFIRMATION_REQUESTED",
                "Clinical Confirmation Requested",
                "An administrator requested your clinical confirmation for a medicine claim.",
                saved.getId()
        );

        return doctorConfirmationService.mapToResponse(saved);
    }

    private void recordAudit(UUID adminId, String action, String entityType, UUID entityId, String reason, Map<String, UUID> additionalIds) {
        Map<String, Object> details = new HashMap<>();
        details.put("action", action);
        details.put("adminId", adminId.toString());
        details.put("entityId", entityId.toString());
        if (reason != null && !reason.isBlank()) {
            details.put("reason", reason);
        }
        if (additionalIds != null) {
            additionalIds.forEach((k, v) -> details.put(k, v.toString()));
        }

        try {
            String json = objectMapper.writeValueAsString(details);
            auditService.record(adminId, action, entityType, entityId, json);
        } catch (Exception ex) {
            log.error("Failed to record audit log: {}", ex.getMessage(), ex);
            throw new RuntimeException("Audit recording failed: " + ex.getMessage(), ex);
        }
    }
}
