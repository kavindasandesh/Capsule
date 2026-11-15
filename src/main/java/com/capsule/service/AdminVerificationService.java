package com.capsule.service;

import com.capsule.domain.*;
import com.capsule.dto.*;
import com.capsule.exception.BadRequestException;
import com.capsule.exception.ConflictException;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminVerificationService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final ListingRepository listingRepository;
    private final DoctorConfirmationRepository doctorConfirmationRepository;
    private final AuditLogRepository auditLogRepository;
    private final StoredFileRepository storedFileRepository;
    private final ClaimRepository claimRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final ListingService listingService;
    private final PrescriptionService prescriptionService;
    private final DoctorConfirmationService doctorConfirmationService;

    // ==========================================
    // USER QUEUES & ACTIONS
    // ==========================================

    @Transactional(readOnly = true)
    public PageResponse<UserAdminResponse> getPendingUsers(Pageable pageable) {
        Page<User> page = userRepository.findByVerificationStatus(VerificationStatus.PENDING, pageable);
        return PageResponse.of(page.map(this::mapUserToAdminResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<UserAdminResponse> getUsers(VerificationStatus status, UserRole role, Pageable pageable) {
        Page<User> page;
        if (status != null && role != null) {
            page = userRepository.findByVerificationStatusAndRole(status, role, pageable);
        } else if (status != null) {
            page = userRepository.findByVerificationStatus(status, pageable);
        } else if (role != null) {
            page = userRepository.findByRole(role, pageable);
        } else {
            page = userRepository.findAll(pageable);
        }
        return PageResponse.of(page.map(this::mapUserToAdminResponse));
    }

    @Transactional(readOnly = true)
    public UserAdminResponse getUserDetail(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        return mapUserToAdminResponse(user);
    }

    @Transactional(readOnly = true)
    public List<FileUploadResponse> getUserFiles(UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found: " + userId);
        }
        List<StoredFile> files = storedFileRepository.findByOwnerIdOrderByCreatedAtDesc(userId);
        return files.stream()
                .map(f -> FileUploadResponse.builder()
                        .id(f.getId())
                        .purpose(f.getPurpose())
                        .originalName(f.getOriginalName())
                        .contentType(f.getContentType())
                        .sizeBytes(f.getSizeBytes())
                        .createdAt(f.getCreatedAt())
                        .build())
                .toList();
    }

    @Transactional
    public UserAdminResponse approveUser(UUID userId, UUID adminId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        // Approving a user requires at least one NIC file
        boolean hasNic = storedFileRepository.existsByOwnerIdAndPurpose(userId, FilePurpose.NIC);
        if (!hasNic) {
            throw new BadRequestException("Cannot approve user: at least one NIC file is required");
        }

        // PHARMACY donors also need a PHARMACY_LICENSE file
        if (user.getRole() == UserRole.DONOR && user.getDonorType() == DonorType.PHARMACY) {
            boolean hasLicense = storedFileRepository.existsByOwnerIdAndPurpose(userId, FilePurpose.PHARMACY_LICENSE);
            if (!hasLicense) {
                throw new BadRequestException("Cannot approve PHARMACY donor: PHARMACY_LICENSE file is required");
            }
        }

        user.setVerificationStatus(VerificationStatus.APPROVED);
        user.setVerifiedBy(adminId);
        user.setVerifiedAt(Instant.now());
        user.setRejectionReason(null);

        User saved = userRepository.save(user);

        // Record audit inside the same transaction
        recordAudit(adminId, "USER_APPROVE", "users", userId, null, null);

        // Notify user
        notificationService.create(
                userId,
                "USER_APPROVED",
                "Account Approved",
                "Your account verification has been approved.",
                userId
        );

        log.info("User APPROVED: id={} by admin={}", userId, adminId);
        return mapUserToAdminResponse(saved);
    }

    @Transactional
    public UserAdminResponse rejectUser(UUID userId, String reason, UUID adminId) {
        if (reason == null || reason.trim().isBlank()) {
            throw new BadRequestException("Rejection reason cannot be blank");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        user.setVerificationStatus(VerificationStatus.REJECTED);
        user.setVerifiedBy(adminId);
        user.setVerifiedAt(Instant.now());
        user.setRejectionReason(reason.trim());

        User saved = userRepository.save(user);

        // Record audit inside the same transaction
        recordAudit(adminId, "USER_REJECT", "users", userId, reason.trim(), null);

        // Notify user
        notificationService.create(
                userId,
                "USER_REJECTED",
                "Account Verification Rejected",
                "Your account verification was rejected: " + reason.trim(),
                userId
        );

        log.info("User REJECTED: id={} by admin={} reason={}", userId, adminId, reason);
        return mapUserToAdminResponse(saved);
    }

    @Transactional
    public UserAdminResponse blockUser(UUID userId, String reason, UUID adminId) {
        if (userId.equals(adminId)) {
            throw new BadRequestException("Admins cannot block their own account");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        if (user.getRole() == UserRole.ADMIN) {
            throw new BadRequestException("Admins cannot block another administrator");
        }

        if (reason == null || reason.trim().isBlank()) {
            throw new BadRequestException("Blocking reason cannot be blank");
        }

        user.setBlocked(true);
        refreshTokenRepository.deleteByUserId(userId);
        User saved = userRepository.save(user);

        // Phase 5 cascade rules:
        // 1. Cancel their REQUESTED claims and REQUESTED claims against their listings
        // 2. Set claims already ADMIN_APPROVED or HANDOVER_ARRANGED to ISSUE_REPORTED
        List<Claim> claims = claimRepository.findAllByUserIdAsPatientOrDonor(userId);
        for (Claim claim : claims) {
            if (claim.getStatus() == ClaimStatus.REQUESTED) {
                claim.setStatus(ClaimStatus.CANCELLED);
                claim.setCancelReason("Account suspended: " + reason.trim());
                claim.setCancelledBy(adminId);
                claim.setCancelledAt(Instant.now());
                claimRepository.save(claim);

                boolean isPatientBlocked = claim.getPatient().getId().equals(userId);
                UUID otherParty = isPatientBlocked ? claim.getListing().getDonor().getId() : claim.getPatient().getId();
                String notifMsg = isPatientBlocked ?
                        "A pending claim by patient " + claim.getPatient().getPublicAlias() + " was cancelled due to an account suspension." :
                        "A pending claim for medicine " + claim.getListing().getCatalog().getDisplayName() + " was cancelled due to an account suspension.";
                notificationService.create(
                        otherParty,
                        "CLAIM_CANCELLED",
                        "Claim Cancelled",
                        notifMsg,
                        claim.getId()
                );
            } else if (claim.getStatus() == ClaimStatus.ADMIN_APPROVED || claim.getStatus() == ClaimStatus.HANDOVER_ARRANGED) {
                claim.setStatus(ClaimStatus.ISSUE_REPORTED);
                claim.setIssueReason("Account suspended: " + reason.trim());
                claim.setIssueReportedBy(adminId);
                claim.setIssueReportedAt(Instant.now());
                claimRepository.save(claim);

                boolean isPatientBlocked = claim.getPatient().getId().equals(userId);
                UUID otherParty = isPatientBlocked ? claim.getListing().getDonor().getId() : claim.getPatient().getId();
                String notifMsg = isPatientBlocked ?
                        "An active claim by patient " + claim.getPatient().getPublicAlias() + " has been flagged with an issue due to an account suspension." :
                        "An active claim for medicine " + claim.getListing().getCatalog().getDisplayName() + " has been flagged with an issue due to an account suspension.";
                notificationService.create(
                        otherParty,
                        "CLAIM_ISSUE_REPORTED",
                        "Issue Reported on Claim",
                        notifMsg,
                        claim.getId()
                );
            }
        }

        // 3. Withdraw their APPROVED listings that have quantity_reserved == 0
        List<Listing> listingsToWithdraw = listingRepository.findApprovedListingsWithZeroReservedByDonorId(userId);
        for (Listing l : listingsToWithdraw) {
            l.setStatus(ListingStatus.WITHDRAWN);
            listingRepository.save(l);
        }

        // Record audit inside the same transaction
        recordAudit(adminId, "USER_BLOCK", "users", userId, reason.trim(), null);

        // Notify blocked user
        notificationService.create(
                userId,
                "USER_BLOCKED",
                "Account Suspended",
                "Your account has been suspended: " + reason.trim(),
                userId
        );

        log.info("User BLOCKED: id={} by admin={} reason={}", userId, adminId, reason);
        return mapUserToAdminResponse(saved);
    }

    @Transactional
    public UserAdminResponse unblockUser(UUID userId, UUID adminId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        user.setBlocked(false);
        User saved = userRepository.save(user);

        // Record audit inside the same transaction
        recordAudit(adminId, "USER_UNBLOCK", "users", userId, null, null);

        // Notify unblocked user
        notificationService.create(
                userId,
                "USER_UNBLOCKED",
                "Account Suspension Lifted",
                "Your account suspension has been lifted.",
                userId
        );

        log.info("User UNBLOCKED: id={} by admin={}", userId, adminId);
        return mapUserToAdminResponse(saved);
    }

    // ==========================================
    // PRESCRIPTION QUEUES & ACTIONS
    // ==========================================

    @Transactional(readOnly = true)
    public PageResponse<PrescriptionResponse> getPendingPrescriptions(Pageable pageable) {
        Page<Prescription> page = prescriptionRepository.findByStatusOrderByCreatedAtDesc("PENDING", pageable);
        return PageResponse.of(page.map(prescriptionService::mapToResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<PrescriptionResponse> getPrescriptions(String status, Pageable pageable) {
        Page<Prescription> page;
        if (status != null && !status.isBlank()) {
            page = prescriptionRepository.findByStatusOrderByCreatedAtDesc(status.toUpperCase(), pageable);
        } else {
            page = prescriptionRepository.findAll(pageable);
        }
        return PageResponse.of(page.map(prescriptionService::mapToResponse));
    }

    @Transactional(readOnly = true)
    public PrescriptionResponse getPrescriptionDetail(UUID prescriptionId) {
        Prescription prescription = prescriptionRepository.findById(prescriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found: " + prescriptionId));
        return prescriptionService.mapToResponse(prescription);
    }

    @Transactional
    public PrescriptionResponse approvePrescription(UUID prescriptionId, UUID adminId) {
        Prescription prescription = prescriptionRepository.findById(prescriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found: " + prescriptionId));

        if (!"PENDING".equalsIgnoreCase(prescription.getStatus())) {
            throw new BadRequestException("Prescription is not in PENDING status: " + prescription.getStatus());
        }

        boolean pendingConfirmation = doctorConfirmationRepository.existsByTargetTypeAndTargetIdAndStatus(
                DoctorConfirmationTargetType.PRESCRIPTION, prescriptionId, DoctorConfirmationStatus.PENDING);
        if (pendingConfirmation) {
            throw new ConflictException("Cannot approve prescription while doctor confirmation is pending");
        }

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin user not found: " + adminId));

        prescription.setStatus("APPROVED");
        prescription.setVerifiedBy(adminId);
        prescription.setVerifiedAt(Instant.now());
        prescription.setRejectionReason(null);

        Prescription saved = prescriptionRepository.save(prescription);

        // Record audit inside the same transaction
        recordAudit(adminId, "PRESCRIPTION_APPROVE", "prescriptions", prescriptionId, null, null);

        // Notify patient
        notificationService.create(
                prescription.getPatientId(),
                "PRESCRIPTION_APPROVED",
                "Prescription Approved",
                "Your prescription has been approved by an administrator.",
                prescription.getId()
        );

        log.info("Prescription APPROVED: id={} by admin={}", prescriptionId, adminId);
        return prescriptionService.mapToResponse(saved);
    }

    @Transactional
    public PrescriptionResponse rejectPrescription(UUID prescriptionId, String reason, UUID adminId) {
        if (reason == null || reason.trim().isBlank()) {
            throw new BadRequestException("Rejection reason cannot be blank");
        }

        Prescription prescription = prescriptionRepository.findById(prescriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found: " + prescriptionId));

        if (!"PENDING".equalsIgnoreCase(prescription.getStatus())) {
            throw new BadRequestException("Prescription is not in PENDING status: " + prescription.getStatus());
        }

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin user not found: " + adminId));

        prescription.setStatus("REJECTED");
        prescription.setVerifiedBy(adminId);
        prescription.setVerifiedAt(Instant.now());
        prescription.setRejectionReason(reason.trim());

        Prescription saved = prescriptionRepository.save(prescription);

        // Record audit inside the same transaction
        recordAudit(adminId, "PRESCRIPTION_REJECT", "prescriptions", prescriptionId, reason.trim(), null);

        // Notify patient
        notificationService.create(
                prescription.getPatientId(),
                "PRESCRIPTION_REJECTED",
                "Prescription Rejected",
                "Your prescription was rejected: " + reason.trim(),
                prescription.getId()
        );

        log.info("Prescription REJECTED: id={} by admin={} reason={}", prescriptionId, adminId, reason);
        return prescriptionService.mapToResponse(saved);
    }

    @Transactional
    public DoctorConfirmationResponse requestDoctorConfirmation(
            UUID prescriptionId, UUID doctorId, String note, UUID adminId) {
        return requestDoctorConfirmationForPrescription(prescriptionId, doctorId, note, adminId);
    }

    @Transactional
    public DoctorConfirmationResponse requestDoctorConfirmationForPrescription(
            UUID prescriptionId, UUID doctorId, String note, UUID adminId) {

        Prescription prescription = prescriptionRepository.findById(prescriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found: " + prescriptionId));

        User doctor = userRepository.findById(doctorId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor not found: " + doctorId));

        if (doctor.getRole() != UserRole.DOCTOR || doctor.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new BadRequestException("Target user is not an approved DOCTOR");
        }

        boolean duplicatePending = doctorConfirmationRepository.existsByTargetTypeAndTargetIdAndDoctorIdAndStatus(
                DoctorConfirmationTargetType.PRESCRIPTION,
                prescription.getId(),
                doctor.getId(),
                DoctorConfirmationStatus.PENDING
        );
        if (duplicatePending) {
            throw new ConflictException("A pending confirmation request already exists for this prescription and doctor");
        }

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin not found: " + adminId));

        DoctorConfirmation confirmation = DoctorConfirmation.builder()
                .targetType(DoctorConfirmationTargetType.PRESCRIPTION)
                .targetId(prescription.getId())
                .requestedBy(admin)
                .doctor(doctor)
                .status(DoctorConfirmationStatus.PENDING)
                .note(note)
                .build();

        DoctorConfirmation saved = doctorConfirmationRepository.save(confirmation);

        // Record audit inside the same transaction
        Map<String, UUID> additionalIds = Map.of("doctorId", doctorId);
        recordAudit(adminId, "PRESCRIPTION_REQUEST_DOCTOR_CONFIRMATION", "prescriptions", prescriptionId, note, additionalIds);

        // Notify doctor
        notificationService.create(
                doctorId,
                "CONFIRMATION_REQUESTED",
                "Clinical Confirmation Requested",
                "An administrator requested your clinical confirmation for a prescription.",
                saved.getId()
        );

        log.info("Doctor confirmation requested for prescription {}: id={} doctor={}",
                prescriptionId, saved.getId(), doctorId);
        return doctorConfirmationService.mapToResponse(saved);
    }

    // ==========================================
    // LISTING QUEUES & ACTIONS
    // ==========================================

    @Transactional(readOnly = true)
    public PageResponse<ListingResponse> getPendingListings(Pageable pageable) {
        Page<Listing> page = listingRepository.findByStatus(ListingStatus.PENDING, pageable);
        return PageResponse.of(page.map(listingService::mapToResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<ListingResponse> getListings(ListingStatus status, Pageable pageable) {
        Page<Listing> page;
        if (status != null) {
            page = listingRepository.findByStatus(status, pageable);
        } else {
            page = listingRepository.findAll(pageable);
        }
        return PageResponse.of(page.map(listingService::mapToResponse));
    }

    @Transactional(readOnly = true)
    public ListingResponse getListingDetail(UUID listingId) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + listingId));
        return listingService.mapToResponse(listing);
    }

    @Transactional
    public ListingResponse verifySpecialRisk(UUID listingId, UUID adminId) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + listingId));

        if (!"D".equalsIgnoreCase(listing.getCatalog().getHandlingClass())) {
            throw new BadRequestException("Listing is not a special-risk (Class D) medicine");
        }

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin user not found: " + adminId));

        listing.setSpecialRiskVerified(true);
        listing.setSpecialRiskVerifiedBy(admin);
        listing.setSpecialRiskVerifiedAt(Instant.now());

        Listing saved = listingRepository.save(listing);

        // Record audit inside the same transaction
        recordAudit(adminId, "LISTING_VERIFY_SPECIAL_RISK", "listings", listingId, null, null);

        log.info("Listing special-risk VERIFIED: id={} by admin={}", listingId, adminId);
        return listingService.mapToResponse(saved);
    }

    @Transactional
    public ListingResponse approveListing(UUID listingId, UUID adminId) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + listingId));

        if (listing.getStatus() != ListingStatus.PENDING) {
            throw new BadRequestException("Listing is not in PENDING status: " + listing.getStatus());
        }

        // Special-risk gate: Class D requires verification first
        if ("D".equalsIgnoreCase(listing.getCatalog().getHandlingClass()) && listing.getSpecialRiskVerifiedBy() == null) {
            throw new BadRequestException("Special-risk (Class D) listing requires special-risk verification before approval");
        }

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin user not found: " + adminId));

        listing.setStatus(ListingStatus.APPROVED);
        listing.setVerifiedBy(admin);
        listing.setVerifiedAt(Instant.now());
        listing.setRejectionReason(null);

        Listing saved = listingRepository.save(listing);

        // Record audit inside the same transaction
        recordAudit(adminId, "LISTING_APPROVE", "listings", listingId, null, null);

        // Notify donor
        notificationService.create(
                listing.getDonor().getId(),
                "LISTING_APPROVED",
                "Listing Approved",
                "Your medicine listing for " + listing.getCatalog().getDisplayName() + " has been approved.",
                listing.getId()
        );

        log.info("Listing APPROVED: id={} by admin={}", listingId, adminId);
        return listingService.mapToResponse(saved);
    }

    @Transactional
    public ListingResponse rejectListing(UUID listingId, String reason, UUID adminId) {
        if (reason == null || reason.trim().isBlank()) {
            throw new BadRequestException("Rejection reason cannot be blank");
        }

        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + listingId));

        if (listing.getStatus() != ListingStatus.PENDING) {
            throw new BadRequestException("Listing is not in PENDING status: " + listing.getStatus());
        }

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin user not found: " + adminId));

        listing.setStatus(ListingStatus.REJECTED);
        listing.setVerifiedBy(admin);
        listing.setVerifiedAt(Instant.now());
        listing.setRejectionReason(reason.trim());

        Listing saved = listingRepository.save(listing);

        // Record audit inside the same transaction
        recordAudit(adminId, "LISTING_REJECT", "listings", listingId, reason.trim(), null);

        // Notify donor
        notificationService.create(
                listing.getDonor().getId(),
                "LISTING_REJECTED",
                "Listing Rejected",
                "Your medicine listing was rejected: " + reason.trim(),
                listing.getId()
        );

        log.info("Listing REJECTED: id={} by admin={} reason={}", listingId, adminId, reason);
        return listingService.mapToResponse(saved);
    }

    // ==========================================
    // AUDIT LOGS QUERY
    // ==========================================

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> getAuditLogs(UUID adminId, String action, String entityType, UUID entityId, Pageable pageable) {
        Page<AuditLog> page = auditLogRepository.findWithFilters(adminId, action, entityType, entityId, pageable);
        return PageResponse.of(page.map(this::mapAuditLogToResponse));
    }

    // ==========================================
    // SANITIZED AUDIT RECORDING HELPER
    // ==========================================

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
            log.error("Failed to serialize or record audit log: {}", ex.getMessage(), ex);
            throw new RuntimeException("Audit recording failed: " + ex.getMessage(), ex);
        }
    }

    private UserAdminResponse mapUserToAdminResponse(User user) {
        return UserAdminResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .phone(user.getPhone())
                .role(user.getRole())
                .donorType(user.getDonorType())
                .nicNumber(user.getNicNumber())
                .district(user.getDistrict())
                .latitude(user.getLatitude())
                .longitude(user.getLongitude())
                .verificationStatus(user.getVerificationStatus())
                .rejectionReason(user.getRejectionReason())
                .verifiedBy(user.getVerifiedBy())
                .verifiedAt(user.getVerifiedAt())
                .isBlocked(user.isBlocked())
                .pharmacyName(user.getPharmacyName())
                .pharmacyRegistrationNo(user.getPharmacyRegistrationNo())
                .pharmacyLicenseNo(user.getPharmacyLicenseNo())
                .doctorCouncilRegNo(user.getDoctorCouncilRegNo())
                .publicAlias(user.getPublicAlias())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }

    private AuditLogResponse mapAuditLogToResponse(AuditLog log) {
        return AuditLogResponse.builder()
                .id(log.getId())
                .adminId(log.getAdminId())
                .action(log.getAction())
                .entityType(log.getEntityType())
                .entityId(log.getEntityId())
                .details(log.getDetails())
                .createdAt(log.getCreatedAt())
                .build();
    }
}
