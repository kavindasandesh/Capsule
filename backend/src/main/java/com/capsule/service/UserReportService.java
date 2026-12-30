package com.capsule.service;

import com.capsule.domain.*;
import com.capsule.dto.*;
import com.capsule.exception.BadRequestException;
import com.capsule.exception.ConflictException;
import com.capsule.exception.ForbiddenException;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.ClaimRepository;
import com.capsule.repository.ListingRepository;
import com.capsule.repository.ReportRepository;
import com.capsule.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserReportService {

    private final ReportRepository reportRepository;
    private final UserRepository userRepository;
    private final ListingRepository listingRepository;
    private final ClaimRepository claimRepository;
    private final AdminVerificationService adminVerificationService;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Value("${capsule.reports.max-per-day:10}")
    private int maxReportsPerDay;

    @Transactional
    public UserReportResponse createReport(CreateReportRequest request, UUID reporterId) {
        User reporter = userRepository.findById(reporterId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + reporterId));

        if (reporter.isBlocked()) {
            throw new ForbiddenException("Blocked users cannot submit reports");
        }
        if (reporter.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new ForbiddenException("Only verified, approved users can submit reports");
        }

        // Daily rate limit
        Instant startOfDay = LocalDate.now(clock).atStartOfDay(clock.getZone()).toInstant();
        int countToday = reportRepository.countByReporterIdAndCreatedAtGreaterThanEqual(reporterId, startOfDay);
        if (countToday >= maxReportsPerDay) {
            throw new BadRequestException("Daily report limit reached (" + maxReportsPerDay + " reports per day)");
        }

        Report report = Report.builder()
                .reporter(reporter)
                .reportType(request.getReportType())
                .description(request.getDescription().trim())
                .status(ReportStatus.OPEN)
                .build();

        if (request.getReportType() == ReportType.SUSPICIOUS_LISTING) {
            if (request.getListingId() == null) {
                throw new BadRequestException("listingId is required for SUSPICIOUS_LISTING report");
            }
            Listing listing = listingRepository.findById(request.getListingId())
                    .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + request.getListingId()));

            if (listing.getDonor().getId().equals(reporterId)) {
                throw new BadRequestException("You cannot report your own listing");
            }

            boolean duplicate = reportRepository.existsByReporterIdAndReportedListingIdAndStatusIn(
                    reporterId, listing.getId(), List.of(ReportStatus.OPEN, ReportStatus.REVIEWED));
            if (duplicate) {
                throw new ConflictException("You already have an active report for this listing");
            }

            report.setReportedListing(listing);
        } else if (request.getReportType() == ReportType.SUSPICIOUS_USER) {
            if (request.getClaimId() == null) {
                throw new BadRequestException("claimId is required for SUSPICIOUS_USER report");
            }
            Claim claim = claimRepository.findById(request.getClaimId())
                    .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + request.getClaimId()));

            boolean isPatient = claim.getPatient().getId().equals(reporterId);
            boolean isDonor = claim.getListing().getDonor().getId().equals(reporterId);
            if (!isPatient && !isDonor) {
                // Must return 404 so existence is not leaked to unrelated users
                throw new ResourceNotFoundException("Claim not found: " + request.getClaimId());
            }

            User counterparty = isPatient ? claim.getListing().getDonor() : claim.getPatient();

            boolean duplicate = reportRepository.existsByReporterIdAndReportedUserIdAndStatusIn(
                    reporterId, counterparty.getId(), List.of(ReportStatus.OPEN, ReportStatus.REVIEWED));
            if (duplicate) {
                throw new ConflictException("You already have an active report for this user");
            }

            report.setReportedUser(counterparty);
            report.setClaim(claim);
        }

        Report saved = reportRepository.save(report);
        log.info("Report created: id={} by reporter={} type={}", saved.getId(), reporterId, saved.getReportType());

        return mapToUserResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<UserReportResponse> getMine(UUID reporterId, Pageable pageable) {
        Page<Report> page = reportRepository.findByReporterIdOrderByCreatedAtDesc(reporterId, pageable);
        return PageResponse.of(page.map(this::mapToUserResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminReportResponse> getAdminReports(ReportStatus status, ReportType type, Pageable pageable) {
        Page<Report> page = reportRepository.findAdminReportsFilterable(status, type, pageable);
        return PageResponse.of(page.map(this::mapToAdminResponse));
    }

    @Transactional(readOnly = true)
    public AdminReportResponse getAdminReportDetail(UUID reportId) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found: " + reportId));
        return mapToAdminResponse(report);
    }

    @Transactional
    public AdminReportResponse startReview(UUID reportId, UUID adminId) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found: " + reportId));

        if (report.getStatus() != ReportStatus.OPEN) {
            throw new BadRequestException("Report is not in OPEN status: " + report.getStatus());
        }

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin not found: " + adminId));

        report.setStatus(ReportStatus.REVIEWED);
        report.setReviewedBy(admin);

        Report saved = reportRepository.save(report);
        log.info("Report review started: id={} by admin={}", reportId, adminId);
        return mapToAdminResponse(saved);
    }

    @Transactional
    public AdminReportResponse resolveReport(UUID reportId, ResolveReportRequest request, UUID adminId) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found: " + reportId));

        if (report.getStatus() != ReportStatus.OPEN && report.getStatus() != ReportStatus.REVIEWED) {
            throw new BadRequestException("Report cannot be resolved in status: " + report.getStatus());
        }

        String action = request.getAction().toUpperCase().trim();
        String note = request.getNote().trim();

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin not found: " + adminId));

        switch (action) {
            case "DISMISS" -> report.setStatus(ReportStatus.DISMISSED);
            case "RESOLVE_NO_ACTION" -> report.setStatus(ReportStatus.RESOLVED);
            case "BLOCK_USER" -> {
                if (report.getReportedUser() == null) {
                    throw new BadRequestException("Cannot block user on a listing-only report");
                }
                adminVerificationService.blockUser(report.getReportedUser().getId(), note, adminId);
                report.setStatus(ReportStatus.RESOLVED);
            }
            case "REJECT_LISTING" -> {
                if (report.getReportedListing() == null) {
                    throw new BadRequestException("Cannot reject listing on a user-only report");
                }
                Listing listing = listingRepository.findByIdWithPessimisticLock(report.getReportedListing().getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Reported listing not found"));
                if (listing.getQuantityReserved() > 0) {
                    throw new ConflictException("Cannot reject listing while " + listing.getQuantityReserved() +
                            " units are reserved for active claims. Resolve active claims first.");
                }
                List<Claim> requestedClaims = claimRepository.findRequestedClaimsByListingId(listing.getId());
                for (Claim claim : requestedClaims) {
                    claim.setStatus(ClaimStatus.CANCELLED);
                    claim.setCancelReason("Listing rejected following report review: " + note);
                    claim.setCancelledBy(adminId);
                    claim.setCancelledAt(Instant.now());
                    claimRepository.save(claim);

                    notificationService.create(
                            claim.getPatient().getId(),
                            "CLAIM_CANCELLED",
                            "Claim Request Cancelled",
                            "The listing for " + listing.getCatalog().getDisplayName() + " was removed by an administrator.",
                            claim.getId()
                    );
                }
                listing.setStatus(ListingStatus.REJECTED);
                listing.setRejectionReason(note);
                listingRepository.save(listing);
                report.setStatus(ReportStatus.RESOLVED);
            }
            default -> throw new BadRequestException("Invalid resolution action: " + action +
                    ". Must be one of: DISMISS, RESOLVE_NO_ACTION, BLOCK_USER, REJECT_LISTING");
        }

        report.setReviewedBy(admin);
        report.setResolutionNote(note);

        Report saved = reportRepository.save(report);

        // Audit in the same transaction
        Map<String, Object> auditMap = new java.util.LinkedHashMap<>();
        auditMap.put("reportId", saved.getId().toString());
        auditMap.put("action", action);
        auditMap.put("reason", note);
        String detailsJson;
        try {
            detailsJson = objectMapper.writeValueAsString(auditMap);
        } catch (Exception e) {
            detailsJson = "{\"action\":\"" + action + "\"}";
        }

        auditService.record(
                adminId,
                "REPORT_RESOLVE_" + action,
                "reports",
                saved.getId(),
                detailsJson
        );

        // Notify reporter with generic message (no PII, reported party is not notified of the report)
        notificationService.create(
                report.getReporter().getId(),
                "USER_REPORT_RESOLVED",
                "Your Report Was Reviewed",
                "Your report has been reviewed and resolved by our administration team.",
                saved.getId()
        );

        log.info("Report resolved: id={} action={} by admin={}", reportId, action, adminId);
        return mapToAdminResponse(saved);
    }

    private UserReportResponse mapToUserResponse(Report r) {
        return UserReportResponse.builder()
                .id(r.getId())
                .reportType(r.getReportType())
                .listingId(r.getReportedListing() != null ? r.getReportedListing().getId() : null)
                .claimId(r.getClaim() != null ? r.getClaim().getId() : null)
                .description(r.getDescription())
                .status(r.getStatus())
                .createdAt(r.getCreatedAt())
                .build();
    }

    private AdminReportResponse mapToAdminResponse(Report r) {
        return AdminReportResponse.builder()
                .id(r.getId())
                .reportType(r.getReportType())
                .reporterId(r.getReporter().getId())
                .reporterEmail(r.getReporter().getEmail())
                .reporterFullName(r.getReporter().getFullName())
                .reportedUserId(r.getReportedUser() != null ? r.getReportedUser().getId() : null)
                .reportedUserEmail(r.getReportedUser() != null ? r.getReportedUser().getEmail() : null)
                .reportedUserFullName(r.getReportedUser() != null ? r.getReportedUser().getFullName() : null)
                .reportedListingId(r.getReportedListing() != null ? r.getReportedListing().getId() : null)
                .claimId(r.getClaim() != null ? r.getClaim().getId() : null)
                .description(r.getDescription())
                .status(r.getStatus())
                .reviewedBy(r.getReviewedBy() != null ? r.getReviewedBy().getId() : null)
                .resolutionNote(r.getResolutionNote())
                .createdAt(r.getCreatedAt())
                .updatedAt(r.getUpdatedAt())
                .build();
    }
}
