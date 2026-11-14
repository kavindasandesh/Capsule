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

        // Record audit inside the same transaction
        recordAudit(adminId, "USER_BLOCK", "users", userId, reason.trim(), null);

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

        // Admin cannot approve a prescription while a doctor confirmation for it is PENDING
        boolean hasPendingDoctorConfirmation = doctorConfirmationRepository
                .existsByTargetTypeAndTargetIdAndStatus(
                        DoctorConfirmationTargetType.PRESCRIPTION,
                        prescription.getId(),
                        DoctorConfirmationStatus.PENDING
                );
        if (hasPendingDoctorConfirmation) {
            throw new ConflictException("Cannot approve prescription while doctor confirmation is pending");
        }

        prescription.setStatus("APPROVED");
        prescription.setVerifiedBy(adminId);
        prescription.setVerifiedAt(Instant.now());
        prescription.setRejectionReason(null);

        Prescription saved = prescriptionRepository.save(prescription);

        // Record audit inside the same transaction
        recordAudit(adminId, "PRESCRIPTION_APPROVE", "prescriptions", prescriptionId, null, null);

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

        prescription.setStatus("REJECTED");
        prescription.setVerifiedBy(adminId);
        prescription.setVerifiedAt(Instant.now());
        prescription.setRejectionReason(reason.trim());

        Prescription saved = prescriptionRepository.save(prescription);

        // Record audit inside the same transaction
        recordAudit(adminId, "PRESCRIPTION_REJECT", "prescriptions", prescriptionId, reason.trim(), null);

        log.info("Prescription REJECTED: id={} by admin={} reason={}", prescriptionId, adminId, reason);
        return prescriptionService.mapToResponse(saved);
    }

    @Transactional
    public DoctorConfirmationResponse requestDoctorConfirmation(UUID prescriptionId, UUID doctorId, String note, UUID adminId) {
        Prescription prescription = prescriptionRepository.findById(prescriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found: " + prescriptionId));

        User doctor = userRepository.findById(doctorId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor user not found: " + doctorId));

        // The doctor must be an APPROVED DOCTOR
        if (doctor.getRole() != UserRole.DOCTOR || doctor.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new BadRequestException("Target user is not an approved DOCTOR");
        }

        // Duplicate pending request for the same target and doctor returns 409
        boolean duplicatePending = doctorConfirmationRepository
                .existsByTargetTypeAndTargetIdAndDoctorIdAndStatus(
                        DoctorConfirmationTargetType.PRESCRIPTION,
                        prescription.getId(),
                        doctor.getId(),
                        DoctorConfirmationStatus.PENDING
                );
        if (duplicatePending) {
            throw new ConflictException("A pending confirmation request already exists for this prescription and doctor");
        }

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin user not found: " + adminId));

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

        // Class D check: stays PENDING until special-risk verified
        if ("D".equalsIgnoreCase(listing.getCatalog().getHandlingClass()) && !listing.isSpecialRiskVerified()) {
            throw new BadRequestException("Class D listing requires special-risk verification before approval");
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
