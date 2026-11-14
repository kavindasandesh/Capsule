package com.capsule.service;

import com.capsule.domain.*;
import com.capsule.dto.ClaimResponse;
import com.capsule.dto.CreateClaimRequest;
import com.capsule.dto.DonorClaimResponse;
import com.capsule.dto.PageResponse;
import com.capsule.exception.BadRequestException;
import com.capsule.exception.ConflictException;
import com.capsule.exception.ForbiddenException;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.ClaimRepository;
import com.capsule.repository.ListingRepository;
import com.capsule.repository.PrescriptionItemRepository;
import com.capsule.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClaimService {

    @Value("${capsule.matching.handover-buffer-days:14}")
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
            ClaimStatus.COMPLETED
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
            throw new ForbiddenException("Blocked accounts cannot create claims");
        }

        if (patient.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new ForbiddenException("Only approved patient accounts can create claims");
        }

        PrescriptionItem item = prescriptionItemRepository.findById(request.getPrescriptionItemId())
                .orElseThrow(() -> new ResourceNotFoundException("Prescription item not found: " + request.getPrescriptionItemId()));

        Prescription prescription = item.getPrescription();
        if (!prescription.getPatientId().equals(patientId)) {
            throw new ForbiddenException("Cannot claim against a prescription that does not belong to you");
        }

        if (!"APPROVED".equalsIgnoreCase(prescription.getStatus())) {
            throw new BadRequestException("Prescription is not APPROVED: " + prescription.getStatus());
        }

        if (prescription.getValidUntil().isBefore(LocalDate.now())) {
            throw new BadRequestException("Prescription has expired on: " + prescription.getValidUntil());
        }

        Listing listing = listingRepository.findById(request.getListingId())
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + request.getListingId()));

        if (listing.getStatus() != ListingStatus.APPROVED) {
            throw new BadRequestException("Listing is not available for claiming (status: " + listing.getStatus() + ")");
        }

        if (listing.getDonor().isBlocked()) {
            throw new BadRequestException("Listing donor account is currently suspended");
        }

        // Self-claim prevention (Assumption 23)
        if (listing.getDonor().getId().equals(patientId)) {
            throw new BadRequestException("Cannot claim your own medicine listing");
        }

        LocalDate minExpiry = LocalDate.now().plusDays(handoverBufferDays);
        if (!listing.getExpiryDate().isAfter(minExpiry)) {
            throw new BadRequestException("Listing expiry date does not meet the minimum handover buffer requirement");
        }

        if (listing.getQuantityAvailable() < request.getQuantityRequested()) {
            throw new BadRequestException("Requested quantity (" + request.getQuantityRequested() +
                    ") exceeds available listing quantity (" + listing.getQuantityAvailable() + ")");
        }

        // Check duplicate active claim (Assumption 19)
        boolean hasDuplicate = claimRepository.existsByPrescriptionItemIdAndListingIdAndStatusIn(
                item.getId(), listing.getId(), BLOCKING_STATUSES);
        if (hasDuplicate) {
            throw new ConflictException("An active claim already exists for this prescription item and listing");
        }

        // Check remaining prescribed quantity (Assumption 19)
        int alreadyClaimed = claimRepository.sumClaimedQuantityByPrescriptionItem(item.getId(), COUNTING_STATUSES);
        int remainingPrescribed = item.getQuantity() - alreadyClaimed;
        if (request.getQuantityRequested() > remainingPrescribed) {
            throw new BadRequestException("Requested quantity " + request.getQuantityRequested() +
                    " exceeds remaining prescribed quantity (" + remainingPrescribed + ")");
        }

        Claim claim = Claim.builder()
                .prescriptionItem(item)
                .listing(listing)
                .patient(patient)
                .quantityRequested(request.getQuantityRequested())
                .status(ClaimStatus.REQUESTED)
                .build();

        Claim saved = claimRepository.save(claim);
        log.info("Claim created: id={} for item={} listing={} patient={}",
                saved.getId(), item.getId(), listing.getId(), patientId);

        // Notify donor of new claim request
        notificationService.notifyUser(
                listing.getDonor().getId(),
                "New Medicine Claim Request",
                "A patient requested a claim for " + request.getQuantityRequested() + " " +
                        listing.getQuantityUnit() + " of " + listing.getCatalog().getDisplayName() + ".",
                "CLAIM_REQUESTED",
                saved.getId()
        );

        return mapToResponse(saved);
    }

    @Transactional
    public ClaimResponse cancelClaim(UUID claimId, UUID patientId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (!claim.getPatient().getId().equals(patientId)) {
            throw new ResourceNotFoundException("Claim not found: " + claimId);
        }

        if (claim.getStatus() == ClaimStatus.COMPLETED || claim.getStatus() == ClaimStatus.CANCELLED) {
            throw new BadRequestException("Claim is already finalized with status: " + claim.getStatus());
        }

        // Release quantity_reserved only if claim had reached ADMIN_APPROVED or HANDOVER_ARRANGED (Assumption 20)
        if (claim.getStatus() == ClaimStatus.ADMIN_APPROVED || claim.getStatus() == ClaimStatus.HANDOVER_ARRANGED) {
            Listing listing = claim.getListing();
            listing.setQuantityReserved(Math.max(0, listing.getQuantityReserved() - claim.getQuantityRequested()));
            if (listing.getStatus() == ListingStatus.RESERVED && listing.getQuantityAvailable() > 0) {
                listing.setStatus(ListingStatus.APPROVED);
            }
            listingRepository.save(listing);
        }

        claim.setStatus(ClaimStatus.CANCELLED);
        Claim saved = claimRepository.save(claim);

        notificationService.notifyUser(
                claim.getListing().getDonor().getId(),
                "Claim Cancelled",
                "The patient cancelled the claim for " + claim.getListing().getCatalog().getDisplayName() + ".",
                "CLAIM_CANCELLED",
                claim.getId()
        );

        return mapToResponse(saved);
    }

    @Transactional
    public ClaimResponse confirmReceipt(UUID claimId, UUID patientId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (!claim.getPatient().getId().equals(patientId)) {
            throw new ResourceNotFoundException("Claim not found: " + claimId);
        }

        if (claim.getStatus() != ClaimStatus.HANDOVER_ARRANGED) {
            throw new BadRequestException("Receipt cannot be confirmed in status: " + claim.getStatus());
        }

        claim.setPatientConfirmedAt(Instant.now());

        if (claim.getDonorConfirmedAt() != null) {
            finalizeCompletion(claim);
        }

        return mapToResponse(claimRepository.save(claim));
    }

    @Transactional
    public DonorClaimResponse confirmHandover(UUID claimId, UUID donorId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (!claim.getListing().getDonor().getId().equals(donorId)) {
            throw new ResourceNotFoundException("Claim not found: " + claimId);
        }

        if (claim.getStatus() != ClaimStatus.HANDOVER_ARRANGED) {
            throw new BadRequestException("Handover cannot be confirmed in status: " + claim.getStatus());
        }

        claim.setDonorConfirmedAt(Instant.now());

        if (claim.getPatientConfirmedAt() != null) {
            finalizeCompletion(claim);
        }

        return mapToDonorResponse(claimRepository.save(claim));
    }

    @Transactional
    public ClaimResponse reportIssue(UUID claimId, String issueNote, User user) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        boolean isPatient = claim.getPatient().getId().equals(user.getId());
        boolean isDonor = claim.getListing().getDonor().getId().equals(user.getId());

        if (!isPatient && !isDonor && user.getRole() != UserRole.ADMIN) {
            throw new ResourceNotFoundException("Claim not found: " + claimId);
        }

        if (claim.getStatus() != ClaimStatus.HANDOVER_ARRANGED) {
            throw new BadRequestException("Issue can only be reported after handover is arranged (current status: " + claim.getStatus() + ")");
        }

        claim.setStatus(ClaimStatus.ISSUE_REPORTED);
        String updatedNote = (claim.getHandoverNote() != null ? claim.getHandoverNote() + "\n" : "") +
                "[ISSUE REPORTED by " + user.getRole() + "]: " + issueNote;
        claim.setHandoverNote(updatedNote);

        Claim saved = claimRepository.save(claim);

        // Notify the other party
        UUID otherUserId = isPatient ? claim.getListing().getDonor().getId() : claim.getPatient().getId();
        notificationService.notifyUser(
                otherUserId,
                "Handover Issue Reported",
                "An issue was reported during medicine handover: " + issueNote,
                "ISSUE_REPORTED",
                claim.getId()
        );

        return mapToResponse(saved);
    }

    private void finalizeCompletion(Claim claim) {
        claim.setStatus(ClaimStatus.COMPLETED);

        Listing listing = claim.getListing();
        listing.setQuantityReserved(Math.max(0, listing.getQuantityReserved() - claim.getQuantityRequested()));
        listing.setQuantityHandedOver(listing.getQuantityHandedOver() + claim.getQuantityRequested());

        if (listing.getQuantityHandedOver() == listing.getQuantityTotal()) {
            listing.setStatus(ListingStatus.COMPLETED);
        } else if (listing.getQuantityAvailable() > 0 && listing.getStatus() == ListingStatus.RESERVED) {
            listing.setStatus(ListingStatus.APPROVED);
        }

        listingRepository.save(listing);
        log.info("Claim {} COMPLETED! Listing {} inventory updated", claim.getId(), listing.getId());

        notificationService.notifyUser(
                claim.getPatient().getId(),
                "Medicine Handover Completed",
                "You have successfully received " + claim.getQuantityRequested() + " " +
                        listing.getQuantityUnit() + " of " + listing.getCatalog().getDisplayName() + ".",
                "CLAIM_COMPLETED",
                claim.getId()
        );

        notificationService.notifyUser(
                listing.getDonor().getId(),
                "Medicine Donation Completed",
                "Handover of " + claim.getQuantityRequested() + " " + listing.getQuantityUnit() +
                        " of " + listing.getCatalog().getDisplayName() + " has completed successfully. Thank you!",
                "CLAIM_COMPLETED",
                claim.getId()
        );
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

    public ClaimResponse mapToResponse(Claim claim) {
        Listing l = claim.getListing();
        MedicineCatalog c = l.getCatalog();

        return ClaimResponse.builder()
                .id(claim.getId())
                .prescriptionItemId(claim.getPrescriptionItem().getId())
                .prescriptionId(claim.getPrescriptionItem().getPrescription().getId())
                .listingId(l.getId())
                .patientId(claim.getPatient().getId())
                .patientPublicAlias(claim.getPatient().getPublicAlias())
                .donorId(l.getDonor().getId())
                .donorName(l.getDonor().getFullName())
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
                .createdAt(claim.getCreatedAt())
                .updatedAt(claim.getUpdatedAt())
                .build();
    }

    public DonorClaimResponse mapToDonorResponse(Claim claim) {
        Listing l = claim.getListing();
        MedicineCatalog c = l.getCatalog();

        // Strict patient privacy masking: public alias ONLY, zero PII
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
                .handoverNote(claim.getHandoverNote())
                .handoverArrangedAt(claim.getHandoverArrangedAt())
                .donorConfirmedAt(claim.getDonorConfirmedAt())
                .createdAt(claim.getCreatedAt())
                .build();
    }
}
