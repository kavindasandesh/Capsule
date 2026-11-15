package com.capsule.service;

import com.capsule.domain.*;
import com.capsule.dto.ClaimResponse;
import com.capsule.dto.CreateClaimRequest;
import com.capsule.dto.DonorClaimResponse;
import com.capsule.dto.PageResponse;
import com.capsule.exception.BadRequestException;
import com.capsule.exception.ConflictException;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.ClaimRepository;
import com.capsule.repository.ListingRepository;
import com.capsule.repository.PrescriptionItemRepository;
import com.capsule.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClaimService {

    @Value("${capsule.listing.handover-buffer-days:${capsule.matching.handover-buffer-days:14}}")
    private int handoverBufferDays;

    private final ClaimRepository claimRepository;
    private final ListingRepository listingRepository;
    private final PrescriptionItemRepository prescriptionItemRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    public static final List<ClaimStatus> COUNTING_STATUSES = List.of(
            ClaimStatus.REQUESTED,
            ClaimStatus.ADMIN_APPROVED,
            ClaimStatus.HANDOVER_ARRANGED,
            ClaimStatus.COMPLETED,
            ClaimStatus.ISSUE_REPORTED
    );

    public static final List<ClaimStatus> BLOCKING_STATUSES = List.of(
            ClaimStatus.REQUESTED,
            ClaimStatus.ADMIN_APPROVED,
            ClaimStatus.HANDOVER_ARRANGED,
            ClaimStatus.ISSUE_REPORTED
    );

    @Transactional
    public ClaimResponse createClaim(CreateClaimRequest request, UUID patientId) {
        User patient = userRepository.findById(patientId)
                .orElseThrow(() -> new ResourceNotFoundException("Patient not found: " + patientId));

        if (patient.isBlocked()) {
            throw new BadRequestException("Blocked accounts cannot create claims");
        }

        if (patient.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new BadRequestException("Only approved patient accounts can create claims");
        }

        PrescriptionItem item = prescriptionItemRepository.findById(request.getPrescriptionItemId())
                .orElseThrow(() -> new ResourceNotFoundException("Prescription item not found: " + request.getPrescriptionItemId()));

        Prescription prescription = item.getPrescription();
        if (!prescription.getPatientId().equals(patientId)) {
            throw new ResourceNotFoundException("Prescription item does not belong to you");
        }

        if (!"APPROVED".equalsIgnoreCase(prescription.getStatus())) {
            throw new BadRequestException("Prescription is not APPROVED: " + prescription.getStatus());
        }

        if (prescription.getValidUntil().isBefore(LocalDate.now())) {
            throw new BadRequestException("Prescription has expired on: " + prescription.getValidUntil());
        }

        Listing listing = listingRepository.findById(request.getListingId())
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + request.getListingId()));

        // Self-claim check
        if (listing.getDonor().getId().equals(patientId)) {
            throw new BadRequestException("Cannot claim your own medicine listing");
        }

        if (listing.getStatus() != ListingStatus.APPROVED) {
            throw new BadRequestException("Listing is not available for claiming (status: " + listing.getStatus() + ")");
        }

        if (listing.getDonor().isBlocked()) {
            throw new BadRequestException("Listing donor account is currently suspended");
        }

        if (listing.getDonor().getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new BadRequestException("Listing donor is not approved");
        }

        LocalDate minExpiry = LocalDate.now().plusDays(handoverBufferDays);
        if (!listing.getExpiryDate().isAfter(minExpiry)) {
            throw new BadRequestException("Listing expiry date does not meet the minimum handover buffer requirement");
        }

        // Matching catalog, dosage form, quantity unit, and strength
        if (!listing.getCatalog().getId().equals(item.getCatalogId())) {
            throw new BadRequestException("Listing medicine does not match prescription item");
        }

        if (listing.getDosageForm() != item.getDosageForm()) {
            throw new BadRequestException("Listing dosage form does not match prescription item");
        }

        if (listing.getQuantityUnit() != item.getQuantityUnit()) {
            throw new BadRequestException("Listing quantity unit does not match prescription item");
        }

        if (!strengthMatches(item, listing)) {
            throw new BadRequestException("Listing medicine strength does not match prescription item");
        }

        int unreserved = listing.getQuantityAvailable();
        if (unreserved < 1) {
            throw new BadRequestException("Listing has no unreserved quantity remaining");
        }

        int alreadyClaimed = claimRepository.sumClaimedQuantityByPrescriptionItem(item.getId(), COUNTING_STATUSES);
        int remainingNeeded = item.getQuantity() - alreadyClaimed;
        if (remainingNeeded <= 0) {
            throw new BadRequestException("Prescription item has already been fully claimed");
        }

        int requested = request.getQuantityRequested();
        if (requested < 1) {
            throw new BadRequestException("Requested quantity must be at least 1");
        }

        int maxClaimable = Math.min(unreserved, remainingNeeded);
        if (requested > maxClaimable) {
            throw new BadRequestException("Requested quantity (" + requested + ") exceeds maximum claimable quantity (" + maxClaimable + ")");
        }

        // Check active duplicate
        if (claimRepository.existsByPrescriptionItemIdAndListingIdAndStatusIn(item.getId(), listing.getId(), BLOCKING_STATUSES)) {
            throw new ConflictException("An active claim already exists for this prescription item and listing");
        }

        Claim claim = Claim.builder()
                .prescriptionItem(item)
                .listing(listing)
                .patient(patient)
                .quantityRequested(requested)
                .status(ClaimStatus.REQUESTED)
                .build();

        Claim saved;
        try {
            saved = claimRepository.saveAndFlush(claim);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("An active claim already exists for this prescription item and listing");
        }

        // Notify donor of incoming request (patient shown as alias only, zero PII)
        notificationService.create(
                listing.getDonor().getId(),
                "CLAIM_REQUESTED",
                "New Medicine Request",
                "Patient " + patient.getPublicAlias() + " requested " + requested + " " + listing.getQuantityUnit() +
                        " of " + listing.getCatalog().getDisplayName() + ".",
                saved.getId()
        );

        log.info("Claim created: id={}, patient={}, listing={}, qty={}",
                saved.getId(), patient.getPublicAlias(), listing.getId(), requested);

        return mapToResponse(saved);
    }

    @Transactional
    public ClaimResponse cancelClaim(UUID claimId, UUID patientId, String reason) {
        Claim claim = claimRepository.findByIdWithPessimisticLock(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (patientId != null && !claim.getPatient().getId().equals(patientId)) {
            throw new ResourceNotFoundException("Claim not found: " + claimId);
        }

        if (patientId == null && claim.getStatus() != ClaimStatus.REQUESTED) {
            throw new BadRequestException("System timeout can only cancel claims in REQUESTED status, current: " + claim.getStatus());
        }

        if (claim.getStatus() != ClaimStatus.REQUESTED &&
            claim.getStatus() != ClaimStatus.ADMIN_APPROVED &&
            claim.getStatus() != ClaimStatus.HANDOVER_ARRANGED) {
            throw new BadRequestException("Claim cannot be cancelled from current status: " + claim.getStatus());
        }

        // If reserved, release quantity
        if (claim.getStatus() == ClaimStatus.ADMIN_APPROVED || claim.getStatus() == ClaimStatus.HANDOVER_ARRANGED) {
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
        }

        String cancelReason = (reason != null && !reason.trim().isBlank()) ? reason.trim() : (patientId != null ? "Cancelled by patient" : "Cancelled by system");
        claim.setStatus(ClaimStatus.CANCELLED);
        claim.setCancelReason(cancelReason);
        claim.setCancelledBy(patientId);
        claim.setCancelledAt(Instant.now());

        Claim saved = claimRepository.save(claim);

        // Notify donor
        notificationService.create(
                claim.getListing().getDonor().getId(),
                "CLAIM_CANCELLED",
                "Claim Cancelled",
                "Claim for " + claim.getListing().getCatalog().getDisplayName() + " by patient " +
                        claim.getPatient().getPublicAlias() + " was cancelled.",
                saved.getId()
        );

        // If cancelled by system, also notify patient
        if (patientId == null) {
            notificationService.create(
                    claim.getPatient().getId(),
                    "CLAIM_CANCELLED",
                    "Claim Request Cancelled",
                    "Your request for " + claim.getListing().getCatalog().getDisplayName() + " has been cancelled: " + cancelReason,
                    saved.getId()
            );
        }

        log.info("Claim cancelled: id={} by {}", claimId, patientId != null ? patientId : "SYSTEM");
        return mapToResponse(saved);
    }

    @Transactional
    public ClaimResponse confirmHandoverByParty(UUID claimId, UUID userId) {
        Claim claim = claimRepository.findByIdWithPessimisticLock(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        boolean isPatient = claim.getPatient().getId().equals(userId);
        boolean isDonor = claim.getListing().getDonor().getId().equals(userId);

        if (!isPatient && !isDonor) {
            throw new ResourceNotFoundException("Claim not found: " + claimId);
        }

        if (claim.getStatus() != ClaimStatus.HANDOVER_ARRANGED) {
            throw new BadRequestException("Handover confirmation is only allowed when status is HANDOVER_ARRANGED (current: " + claim.getStatus() + ")");
        }

        Instant now = Instant.now();
        if (isPatient) {
            if (claim.getPatientConfirmedAt() == null) {
                claim.setPatientConfirmedAt(now);
                notificationService.create(
                        claim.getListing().getDonor().getId(),
                        "HANDOVER_CONFIRMED_BY_OTHER",
                        "Patient Confirmed Receipt",
                        "Patient " + claim.getPatient().getPublicAlias() + " has confirmed receipt of the medicine.",
                        claim.getId()
                );
            }
        } else {
            if (claim.getDonorConfirmedAt() == null) {
                claim.setDonorConfirmedAt(now);
                notificationService.create(
                        claim.getPatient().getId(),
                        "HANDOVER_CONFIRMED_BY_OTHER",
                        "Donor Confirmed Handover",
                        "The donor has confirmed the handover of your medicine.",
                        claim.getId()
                );
            }
        }

        // When both confirmations exist, complete the handover
        if (claim.getPatientConfirmedAt() != null && claim.getDonorConfirmedAt() != null) {
            Listing listing = listingRepository.findByIdWithPessimisticLock(claim.getListing().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + claim.getListing().getId()));

            claim.setStatus(ClaimStatus.COMPLETED);
            listing.setQuantityReserved(listing.getQuantityReserved() - claim.getQuantityRequested());
            listing.setQuantityHandedOver(listing.getQuantityHandedOver() + claim.getQuantityRequested());

            if (listing.getQuantityHandedOver() == listing.getQuantityTotal()) {
                listing.setStatus(ListingStatus.COMPLETED);
            } else if (listing.getStatus() == ListingStatus.RESERVED &&
                    listing.getQuantityAvailable() > 0 &&
                    listing.getExpiryDate().isAfter(LocalDate.now())) {
                listing.setStatus(ListingStatus.APPROVED);
            }
            listingRepository.save(listing);

            notificationService.create(
                    claim.getPatient().getId(),
                    "CLAIM_COMPLETED",
                    "Medicine Handover Completed",
                    "Handover of " + claim.getListing().getCatalog().getDisplayName() + " has completed successfully.",
                    claim.getId()
            );

            notificationService.create(
                    listing.getDonor().getId(),
                    "CLAIM_COMPLETED",
                    "Donation Handover Completed",
                    "Handover of " + claim.getQuantityRequested() + " " + listing.getQuantityUnit() +
                            " of " + listing.getCatalog().getDisplayName() + " has completed successfully.",
                    claim.getId()
            );
        }

        Claim saved = claimRepository.save(claim);
        return mapToResponse(saved);
    }

    @Transactional
    public ClaimResponse reportIssue(UUID claimId, String reason, UUID userId) {
        if (reason == null || reason.trim().isBlank()) {
            throw new BadRequestException("Issue reason cannot be blank");
        }

        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        boolean isPatient = claim.getPatient().getId().equals(userId);
        boolean isDonor = claim.getListing().getDonor().getId().equals(userId);

        if (!isPatient && !isDonor) {
            throw new ResourceNotFoundException("Claim not found: " + claimId);
        }

        if (claim.getStatus() != ClaimStatus.ADMIN_APPROVED && claim.getStatus() != ClaimStatus.HANDOVER_ARRANGED) {
            throw new BadRequestException("Issues can only be reported from ADMIN_APPROVED or HANDOVER_ARRANGED (current: " + claim.getStatus() + ")");
        }

        claim.setStatus(ClaimStatus.ISSUE_REPORTED);
        claim.setIssueReason(reason.trim());
        claim.setIssueReportedBy(userId);
        claim.setIssueReportedAt(Instant.now());

        Claim saved = claimRepository.save(claim);

        // Notify other party
        UUID otherUserId = isPatient ? claim.getListing().getDonor().getId() : claim.getPatient().getId();
        String messageToOther = isPatient ?
                "An issue was reported by patient " + claim.getPatient().getPublicAlias() + ": " + reason.trim() :
                "An issue was reported by the donor: " + reason.trim();

        notificationService.create(
                otherUserId,
                "CLAIM_ISSUE_REPORTED",
                "Issue Reported on Claim",
                messageToOther,
                saved.getId()
        );

        log.info("Issue reported on claim {} by user {}: {}", claimId, userId, reason);
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<DonorClaimResponse> getDonorRequests(UUID donorId, Pageable pageable) {
        Page<Claim> page = claimRepository.findDonorRequestsUrgentFirst(donorId, pageable);
        return PageResponse.of(page.map(this::mapToDonorResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<ClaimResponse> getPatientClaims(UUID patientId, Pageable pageable) {
        Page<Claim> page = claimRepository.findByPatientIdOrderByCreatedAtDesc(patientId, pageable);
        return PageResponse.of(page.map(this::mapToResponse));
    }

    @Transactional(readOnly = true)
    public ClaimResponse getPatientClaimById(UUID claimId, UUID patientId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (!claim.getPatient().getId().equals(patientId)) {
            throw new ResourceNotFoundException("Claim not found: " + claimId);
        }
        return mapToResponse(claim);
    }

    @Transactional(readOnly = true)
    public PageResponse<DonorClaimResponse> getDonorClaims(UUID donorId, Pageable pageable) {
        Page<Claim> page = claimRepository.findByListingDonorIdOrderByCreatedAtDesc(donorId, pageable);
        return PageResponse.of(page.map(this::mapToDonorResponse));
    }

    @Transactional(readOnly = true)
    public DonorClaimResponse getDonorClaimById(UUID claimId, UUID donorId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (!claim.getListing().getDonor().getId().equals(donorId)) {
            throw new ResourceNotFoundException("Claim not found: " + claimId);
        }
        return mapToDonorResponse(claim);
    }

    private boolean strengthMatches(PrescriptionItem item, Listing listing) {
        if (listing.getCatalog().isCombination()) {
            if (item.getStrengthLabel() == null || listing.getStrengthLabel() == null) {
                return false;
            }
            return item.getStrengthLabel().trim().equalsIgnoreCase(listing.getStrengthLabel().trim());
        } else {
            if (item.getStrengthValue() == null || listing.getStrengthValue() == null ||
                item.getStrengthUnit() == null || listing.getStrengthUnit() == null) {
                return false;
            }
            return item.getStrengthValue().compareTo(listing.getStrengthValue()) == 0 &&
                   item.getStrengthUnit().trim().equalsIgnoreCase(listing.getStrengthUnit().trim());
        }
    }

    public ClaimResponse mapToResponse(Claim claim) {
        Listing l = claim.getListing();
        MedicineCatalog c = l.getCatalog();
        Prescription p = claim.getPrescriptionItem().getPrescription();

        String pharmacyName = l.getDonor().getDonorType() == DonorType.PHARMACY ?
                l.getDonor().getPharmacyName() : null;

        List<String> warnings = new ArrayList<>();
        if ("UNKNOWN".equalsIgnoreCase(c.getNmraStatus())) {
            warnings.add("NMRA registration status is UNKNOWN");
        }
        if ("D".equalsIgnoreCase(c.getHandlingClass())) {
            warnings.add("Class D medicine requires clinical supervision");
        }

        return ClaimResponse.builder()
                .id(claim.getId())
                .prescriptionItemId(claim.getPrescriptionItem().getId())
                .prescriptionId(p.getId())
                .listingId(l.getId())
                .patientId(claim.getPatient().getId())
                .patientPublicAlias(claim.getPatient().getPublicAlias())
                .donorId(l.getDonor().getId())
                .donorType(l.getDonor().getDonorType())
                .donorDistrict(l.getDonor().getDistrict())
                .pharmacyName(pharmacyName)
                .medicineName(c.getDisplayName())
                .catalogCode(c.getCode())
                .handlingClass(c.getHandlingClass())
                .dosageForm(l.getDosageForm())
                .strengthValue(l.getStrengthValue())
                .strengthUnit(l.getStrengthUnit())
                .strengthLabel(l.getStrengthLabel())
                .quantityRequested(claim.getQuantityRequested())
                .quantityUnit(l.getQuantityUnit())
                .status(claim.getStatus())
                .adminId(claim.getAdminId())
                .decisionReason(claim.getDecisionReason())
                .handoverArrangedAt(claim.getHandoverArrangedAt())
                .handoverNote(claim.getHandoverNote())
                .patientConfirmedAt(claim.getPatientConfirmedAt())
                .donorConfirmedAt(claim.getDonorConfirmedAt())
                .issueReason(claim.getIssueReason())
                .issueReportedBy(claim.getIssueReportedBy())
                .issueReportedAt(claim.getIssueReportedAt())
                .cancelReason(claim.getCancelReason())
                .cancelledBy(claim.getCancelledBy())
                .cancelledAt(claim.getCancelledAt())
                .prescriptionStatus(p.getStatus())
                .prescriptionValidUntil(p.getValidUntil())
                .prescriptionUrgent(p.isUrgent())
                .donorVerificationStatus(l.getDonor().getVerificationStatus())
                .donorBlocked(l.getDonor().isBlocked())
                .warnings(warnings)
                .createdAt(claim.getCreatedAt())
                .updatedAt(claim.getUpdatedAt())
                .build();
    }

    public DonorClaimResponse mapToDonorResponse(Claim claim) {
        Listing l = claim.getListing();
        MedicineCatalog c = l.getCatalog();
        boolean isUrgent = claim.getPrescriptionItem().getPrescription().isUrgent();

        // Strict patient privacy masking: public alias ONLY, zero PII, no prescription or file ids
        return DonorClaimResponse.builder()
                .id(claim.getId())
                .listingId(l.getId())
                .patientPublicAlias(claim.getPatient().getPublicAlias())
                .medicineName(c.getDisplayName())
                .catalogCode(c.getCode())
                .dosageForm(l.getDosageForm())
                .strengthValue(l.getStrengthValue())
                .strengthUnit(l.getStrengthUnit())
                .strengthLabel(l.getStrengthLabel())
                .quantityRequested(claim.getQuantityRequested())
                .quantityUnit(l.getQuantityUnit())
                .status(claim.getStatus())
                .urgent(isUrgent)
                .handoverNote(claim.getHandoverNote())
                .handoverArrangedAt(claim.getHandoverArrangedAt())
                .donorConfirmedAt(claim.getDonorConfirmedAt())
                .createdAt(claim.getCreatedAt())
                .build();
    }
}
