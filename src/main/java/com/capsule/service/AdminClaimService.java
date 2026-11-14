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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminClaimService {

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
        Page<Claim> page = claimRepository.findByStatusOrderByCreatedAtDesc(ClaimStatus.REQUESTED, pageable);
        return PageResponse.of(page.map(claimService::mapToResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<ClaimResponse> getClaims(ClaimStatus status, Pageable pageable) {
        Page<Claim> page;
        if (status != null) {
            page = claimRepository.findByStatusOrderByCreatedAtDesc(status, pageable);
        } else {
            page = claimRepository.findAll(pageable);
        }
        return PageResponse.of(page.map(claimService::mapToResponse));
    }

    @Transactional(readOnly = true)
    public ClaimResponse getClaimDetail(UUID claimId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));
        return claimService.mapToResponse(claim);
    }

    @Transactional
    public ClaimResponse approveClaim(UUID claimId, UUID adminId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (claim.getStatus() != ClaimStatus.REQUESTED) {
            throw new BadRequestException("Claim is not in REQUESTED status: " + claim.getStatus());
        }

        // Lock listing with PESSIMISTIC_WRITE (Assumption 25)
        Listing listing = listingRepository.findByIdWithPessimisticLock(claim.getListing().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + claim.getListing().getId()));

        // Class D check (Assumption 21): requires a CONFIRMED doctor confirmation targeting this claim
        if ("D".equalsIgnoreCase(listing.getCatalog().getHandlingClass())) {
            boolean doctorConfirmed = doctorConfirmationRepository.existsByTargetTypeAndTargetIdAndStatus(
                    DoctorConfirmationTargetType.CLAIM,
                    claim.getId(),
                    DoctorConfirmationStatus.CONFIRMED
            );
            if (!doctorConfirmed) {
                throw new BadRequestException("Class D claim requires a CONFIRMED doctor confirmation before administrative approval");
            }
        }

        // Re-verify that requested quantity is still available
        if (listing.getQuantityAvailable() < claim.getQuantityRequested()) {
            throw new ConflictException("Insufficient available quantity on listing: needed " +
                    claim.getQuantityRequested() + ", available " + listing.getQuantityAvailable());
        }

        // Reserve quantity on listing (Amendment 8)
        listing.setQuantityReserved(listing.getQuantityReserved() + claim.getQuantityRequested());
        if (listing.getQuantityAvailable() == 0) {
            listing.setStatus(ListingStatus.RESERVED);
        }
        listingRepository.save(listing);

        claim.setStatus(ClaimStatus.ADMIN_APPROVED);
        claim.setAdminId(adminId);
        claim.setDecisionReason(null);
        Claim saved = claimRepository.save(claim);

        recordAudit(adminId, "CLAIM_APPROVE", "claims", claimId, null, null);

        notificationService.notifyUser(
                claim.getPatient().getId(),
                "Medicine Claim Approved",
                "Your claim for " + claim.getQuantityRequested() + " " + listing.getQuantityUnit() +
                        " of " + listing.getCatalog().getDisplayName() + " was approved by an administrator.",
                "CLAIM_APPROVED",
                claim.getId()
        );

        notificationService.notifyUser(
                listing.getDonor().getId(),
                "Medicine Claim Approved",
                "A claim on your listing for " + listing.getCatalog().getDisplayName() +
                        " was approved by an administrator. Handover details will follow soon.",
                "CLAIM_APPROVED",
                claim.getId()
        );

        log.info("Claim {} APPROVED by admin {}. Listing {} reserved qty now {}",
                claimId, adminId, listing.getId(), listing.getQuantityReserved());

        return claimService.mapToResponse(saved);
    }

    @Transactional
    public ClaimResponse rejectClaim(UUID claimId, String reason, UUID adminId) {
        if (reason == null || reason.trim().isBlank()) {
            throw new BadRequestException("Rejection reason cannot be blank");
        }

        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (claim.getStatus() == ClaimStatus.COMPLETED || claim.getStatus() == ClaimStatus.ADMIN_REJECTED) {
            throw new BadRequestException("Claim is already in terminal status: " + claim.getStatus());
        }

        // If claim was ADMIN_APPROVED or HANDOVER_ARRANGED, release quantity_reserved (Assumption 20)
        if (claim.getStatus() == ClaimStatus.ADMIN_APPROVED || claim.getStatus() == ClaimStatus.HANDOVER_ARRANGED) {
            Listing listing = listingRepository.findByIdWithPessimisticLock(claim.getListing().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + claim.getListing().getId()));
            listing.setQuantityReserved(Math.max(0, listing.getQuantityReserved() - claim.getQuantityRequested()));
            if (listing.getStatus() == ListingStatus.RESERVED && listing.getQuantityAvailable() > 0) {
                listing.setStatus(ListingStatus.APPROVED);
            }
            listingRepository.save(listing);
        }

        claim.setStatus(ClaimStatus.ADMIN_REJECTED);
        claim.setDecisionReason(reason.trim());
        claim.setAdminId(adminId);
        Claim saved = claimRepository.save(claim);

        recordAudit(adminId, "CLAIM_REJECT", "claims", claimId, reason.trim(), null);

        notificationService.notifyUser(
                claim.getPatient().getId(),
                "Claim Rejected",
                "Your claim for " + claim.getListing().getCatalog().getDisplayName() +
                        " was rejected: " + reason.trim(),
                "CLAIM_REJECTED",
                claim.getId()
        );

        log.info("Claim {} REJECTED by admin {}: {}", claimId, adminId, reason);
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

        notificationService.notifyUser(
                claim.getPatient().getId(),
                "Handover Arranged",
                "Handover instructions for your claim: " + handoverNote.trim(),
                "HANDOVER_ARRANGED",
                claim.getId()
        );

        notificationService.notifyUser(
                claim.getListing().getDonor().getId(),
                "Handover Arranged",
                "Handover instructions for patient " + claim.getPatient().getPublicAlias() + ": " + handoverNote.trim(),
                "HANDOVER_ARRANGED",
                claim.getId()
        );

        log.info("Handover ARRANGED for claim {} by admin {}", claimId, adminId);
        return claimService.mapToResponse(saved);
    }

    @Transactional
    public DoctorConfirmationResponse requestDoctorConfirmation(UUID claimId, UUID doctorId, String note, UUID adminId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        User doctor = userRepository.findById(doctorId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor not found: " + doctorId));

        if (doctor.getRole() != UserRole.DOCTOR || doctor.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new BadRequestException("Target user is not an approved DOCTOR");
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

        notificationService.notifyUser(
                doctorId,
                "Clinical Confirmation Requested",
                "An administrator requested your clinical confirmation for a medicine claim.",
                "CONFIRMATION_REQUESTED",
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
