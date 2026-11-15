package com.capsule.jobs;

import com.capsule.domain.*;
import com.capsule.repository.*;
import com.capsule.service.ClaimService;
import com.capsule.service.NotificationService;
import com.capsule.storage.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("dev")
class ScheduledJobsIntegrationTest {

    @Autowired private ListingExpiryJob listingExpiryJob;
    @Autowired private StaleClaimRequestJob staleClaimRequestJob;
    @Autowired private OrphanFileCleanupJob orphanFileCleanupJob;
    @Autowired private RefreshTokenCleanupJob refreshTokenCleanupJob;

    @Autowired private ListingRepository listingRepository;
    @Autowired private ClaimRepository claimRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private MedicineCatalogRepository catalogRepository;
    @Autowired private StoredFileRepository storedFileRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private PrescriptionRepository prescriptionRepository;
    @Autowired private PrescriptionItemRepository prescriptionItemRepository;
    @Autowired private FileStorageService fileStorageService;
    @Autowired private ClaimService claimService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private static User donor;
    private static User patient;
    private static MedicineCatalog catalogMed;

    private final ZoneId zone = ZoneId.of("Asia/Colombo");
    private final Instant fixedNow = Instant.parse("2026-11-15T10:00:00Z");

    @BeforeEach
    void setUp() {
        if (donor == null) {
            donor = userRepository.findByEmail("job_donor@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("job_donor@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("Job Donor")
                            .role(UserRole.DONOR)
                            .donorType(DonorType.INDIVIDUAL)
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            patient = userRepository.findByEmail("job_patient@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("job_patient@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("Job Patient")
                            .role(UserRole.PATIENT)
                            .publicAlias("PT-JOBPAT")
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            catalogMed = catalogRepository.findByCode("CVD-04").orElseThrow();
        }
    }

    private Listing createListing(ListingStatus status, LocalDate expiryDate, int total, int reserved) {
        Listing listing = Listing.builder()
                .donor(donor)
                .catalog(catalogMed)
                .dosageForm(DosageForm.TABLET)
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("MG")
                .quantityUnit(QuantityUnit.TABLET)
                .quantityTotal(total)
                .quantityReserved(reserved)
                .quantityHandedOver(0)
                .expiryDate(expiryDate)
                .status(status)
                .listingType(ListingType.DONATE)
                .build();
        Listing saved = listingRepository.save(listing);
        jdbcTemplate.update("UPDATE listings SET created_at = ? WHERE id = ?", java.sql.Timestamp.from(fixedNow.minus(10, ChronoUnit.DAYS)), saved.getId());
        return listingRepository.findById(saved.getId()).orElseThrow();
    }

    private Claim createClaim(Listing listing, ClaimStatus status, Instant createdAt) {
        Prescription rx = prescriptionRepository.save(Prescription.builder()
                .patientId(patient.getId())
                .issuedDate(LocalDate.now().minusDays(5))
                .validUntil(LocalDate.now().plusMonths(3))
                .status("APPROVED")
                .build());
        jdbcTemplate.update("UPDATE prescriptions SET created_at = ? WHERE id = ?", java.sql.Timestamp.from(createdAt), rx.getId());

        PrescriptionItem pi = prescriptionItemRepository.save(PrescriptionItem.builder()
                .prescription(rx)
                .catalogId(catalogMed.getId())
                .dosageForm(DosageForm.TABLET)
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("MG")
                .quantity(10)
                .quantityUnit(QuantityUnit.TABLET)
                .build());

        Claim claim = Claim.builder()
                .prescriptionItem(pi)
                .listing(listing)
                .patient(patient)
                .quantityRequested(10)
                .status(status)
                .build();
        Claim saved = claimRepository.save(claim);
        jdbcTemplate.update("UPDATE claims SET created_at = ? WHERE id = ?", java.sql.Timestamp.from(createdAt), saved.getId());
        return claimRepository.findById(saved.getId()).orElseThrow();
    }

    @Test
    @DisplayName("ListingExpiryJob: expires listings with expiry <= today and reserved=0, moves reserved claims to ISSUE_REPORTED")
    void testListingExpiryJobThresholdsAndReservedClaims() {
        LocalDate today = LocalDate.ofInstant(fixedNow, zone);

        // 1. Expired today, reserved = 0 -> becomes EXPIRED
        Listing l1 = createListing(ListingStatus.APPROVED, today, 50, 0);

        // 2. Expired in past, reserved = 0 -> becomes EXPIRED
        Listing l2 = createListing(ListingStatus.PENDING, today.minusDays(5), 30, 0);

        // 3. Not expired yet (today + 1) -> remains APPROVED
        Listing l3 = createListing(ListingStatus.APPROVED, today.plusDays(1), 40, 0);

        // 4. Other status (WITHDRAWN) -> remains untouched
        Listing l4 = createListing(ListingStatus.WITHDRAWN, today.minusDays(2), 20, 0);

        // 5. Expired today with quantityReserved > 0 -> listing kept, claims move to ISSUE_REPORTED
        Listing l5 = createListing(ListingStatus.RESERVED, today, 20, 10);
        Claim claimActive = createClaim(l5, ClaimStatus.ADMIN_APPROVED, fixedNow.minus(2, ChronoUnit.DAYS));

        int processed = listingExpiryJob.processListingExpiries(fixedNow);
        assertThat(processed).isGreaterThanOrEqualTo(3);

        Listing reloaded1 = listingRepository.findById(l1.getId()).orElseThrow();
        assertThat(reloaded1.getStatus()).isEqualTo(ListingStatus.EXPIRED);

        Listing reloaded2 = listingRepository.findById(l2.getId()).orElseThrow();
        assertThat(reloaded2.getStatus()).isEqualTo(ListingStatus.EXPIRED);

        Listing reloaded3 = listingRepository.findById(l3.getId()).orElseThrow();
        assertThat(reloaded3.getStatus()).isEqualTo(ListingStatus.APPROVED);

        Listing reloaded4 = listingRepository.findById(l4.getId()).orElseThrow();
        assertThat(reloaded4.getStatus()).isEqualTo(ListingStatus.WITHDRAWN);

        Listing reloaded5 = listingRepository.findById(l5.getId()).orElseThrow();
        assertThat(reloaded5.getStatus()).isEqualTo(ListingStatus.RESERVED);

        Claim claimReloaded = claimRepository.findById(claimActive.getId()).orElseThrow();
        assertThat(claimReloaded.getStatus()).isEqualTo(ClaimStatus.ISSUE_REPORTED);
        assertThat(claimReloaded.getIssueReason()).isEqualTo("SYSTEM: listing expired");
        assertThat(claimReloaded.getIssueReportedBy()).isNull();

        // Check notifications: donor notification contains patient public alias ONLY, no PII
        List<Notification> donorNotifs = notificationRepository.findByUserIdOrderByCreatedAtDesc(donor.getId(), org.springframework.data.domain.PageRequest.of(0, 50)).getContent();
        assertThat(donorNotifs).anyMatch(n -> n.getMessage().contains(patient.getPublicAlias())
                && !n.getMessage().contains(patient.getEmail())
                && !n.getMessage().contains(patient.getFullName()));

        // Second run changes nothing (idempotent)
        int secondRun = listingExpiryJob.processListingExpiries(fixedNow);
        assertThat(secondRun).isEqualTo(0);
    }

    @Test
    @DisplayName("Quantity release logic sets EXPIRED on an expired listing when reserved units are released")
    void testQuantityReleaseSetsExpiredOnExpiredListing() {
        LocalDate today = LocalDate.ofInstant(fixedNow, zone);
        Listing listing = createListing(ListingStatus.RESERVED, today.minusDays(1), 20, 10);
        Claim claim = createClaim(listing, ClaimStatus.ADMIN_APPROVED, fixedNow.minus(3, ChronoUnit.DAYS));

        // Patient cancels claim -> releases 10 reserved units
        claimService.cancelClaim(claim.getId(), patient.getId(), "Patient cancelled");

        Listing reloaded = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(reloaded.getQuantityReserved()).isEqualTo(0);
        assertThat(reloaded.getStatus()).isEqualTo(ListingStatus.EXPIRED);
    }

    @Test
    @DisplayName("StaleClaimRequestJob: cancels REQUESTED claims older than 7 days and notifies both parties")
    void testStaleClaimRequestJob() {
        Listing listing = createListing(ListingStatus.APPROVED, LocalDate.now().plusMonths(6), 100, 0);

        // 1. Older than 7 days -> cancelled
        Claim c1 = createClaim(listing, ClaimStatus.REQUESTED, fixedNow.minus(8, ChronoUnit.DAYS));

        // 2. Exactly 7 days boundary + 1 hour older -> cancelled
        Claim c2 = createClaim(listing, ClaimStatus.REQUESTED, fixedNow.minus(7, ChronoUnit.DAYS).minus(1, ChronoUnit.HOURS));

        // 3. Younger than 7 days (e.g. 5 days) -> stays REQUESTED
        Claim c3 = createClaim(listing, ClaimStatus.REQUESTED, fixedNow.minus(5, ChronoUnit.DAYS));

        // 4. Other status (ADMIN_APPROVED) older than 7 days -> untouched by stale job
        Claim c4 = createClaim(listing, ClaimStatus.ADMIN_APPROVED, fixedNow.minus(10, ChronoUnit.DAYS));

        int processed = staleClaimRequestJob.processStaleClaims(fixedNow);
        assertThat(processed).isGreaterThanOrEqualTo(2);

        Claim reloaded1 = claimRepository.findById(c1.getId()).orElseThrow();
        assertThat(reloaded1.getStatus()).isEqualTo(ClaimStatus.CANCELLED);
        assertThat(reloaded1.getCancelReason()).isEqualTo("SYSTEM: request timed out");
        assertThat(reloaded1.getCancelledBy()).isNull();

        Claim reloaded2 = claimRepository.findById(c2.getId()).orElseThrow();
        assertThat(reloaded2.getStatus()).isEqualTo(ClaimStatus.CANCELLED);

        Claim reloaded3 = claimRepository.findById(c3.getId()).orElseThrow();
        assertThat(reloaded3.getStatus()).isEqualTo(ClaimStatus.REQUESTED);

        Claim reloaded4 = claimRepository.findById(c4.getId()).orElseThrow();
        assertThat(reloaded4.getStatus()).isEqualTo(ClaimStatus.ADMIN_APPROVED);

        // Second run changes nothing
        int secondRun = staleClaimRequestJob.processStaleClaims(fixedNow);
        assertThat(secondRun).isEqualTo(0);
    }

    @Test
    @DisplayName("OrphanFileCleanupJob: deletes unattached PRESCRIPTION and MEDICINE_PHOTO files older than 7 days, never NIC")
    void testOrphanFileCleanupJob() {
        UUID f1Id = UUID.randomUUID();
        var storeRes1 = fileStorageService.store(f1Id, new ByteArrayInputStream(new byte[]{1, 2, 3}), 3);
        StoredFile orphan1 = storedFileRepository.save(StoredFile.builder()
                .id(f1Id)
                .ownerId(donor.getId())
                .purpose(FilePurpose.MEDICINE_PHOTO)
                .originalName("orphan_photo.jpg")
                .contentType("image/jpeg")
                .sizeBytes(3)
                .storageKey(storeRes1.storageKey())
                .encryptionIv(storeRes1.iv())
                .build());
        jdbcTemplate.update("UPDATE stored_files SET created_at = ? WHERE id = ?", java.sql.Timestamp.from(fixedNow.minus(8, ChronoUnit.DAYS)), orphan1.getId());

        // File younger than 7 days -> preserved
        UUID f2Id = UUID.randomUUID();
        var storeRes2 = fileStorageService.store(f2Id, new ByteArrayInputStream(new byte[]{4, 5, 6}), 3);
        StoredFile youngOrphan = storedFileRepository.save(StoredFile.builder()
                .id(f2Id)
                .ownerId(patient.getId())
                .purpose(FilePurpose.PRESCRIPTION)
                .originalName("young_rx.pdf")
                .contentType("application/pdf")
                .sizeBytes(3)
                .storageKey(storeRes2.storageKey())
                .encryptionIv(storeRes2.iv())
                .build());
        jdbcTemplate.update("UPDATE stored_files SET created_at = ? WHERE id = ?", java.sql.Timestamp.from(fixedNow.minus(3, ChronoUnit.DAYS)), youngOrphan.getId());

        // NIC file older than 7 days -> NEVER touched!
        UUID f3Id = UUID.randomUUID();
        var storeRes3 = fileStorageService.store(f3Id, new ByteArrayInputStream(new byte[]{7, 8, 9}), 3);
        StoredFile nicFile = storedFileRepository.save(StoredFile.builder()
                .id(f3Id)
                .ownerId(patient.getId())
                .purpose(FilePurpose.NIC)
                .originalName("nic.pdf")
                .contentType("application/pdf")
                .sizeBytes(3)
                .storageKey(storeRes3.storageKey())
                .encryptionIv(storeRes3.iv())
                .build());
        jdbcTemplate.update("UPDATE stored_files SET created_at = ? WHERE id = ?", java.sql.Timestamp.from(fixedNow.minus(15, ChronoUnit.DAYS)), nicFile.getId());

        int processed = orphanFileCleanupJob.processOrphanFiles(fixedNow);
        assertThat(processed).isGreaterThanOrEqualTo(1);

        assertThat(storedFileRepository.findById(orphan1.getId())).isEmpty();
        assertThat(storedFileRepository.findById(youngOrphan.getId())).isPresent();
        assertThat(storedFileRepository.findById(nicFile.getId())).isPresent();

        // Cleanup
        fileStorageService.delete(storeRes2.storageKey());
        fileStorageService.delete(storeRes3.storageKey());
    }

    @Test
    @DisplayName("RefreshTokenCleanupJob: cleans up refresh tokens older than 30 days without violating replaced_by FK")
    void testRefreshTokenCleanupJob() {
        RefreshToken token1 = refreshTokenRepository.save(RefreshToken.builder()
                .userId(donor.getId())
                .tokenHash("hash_expired_1_" + UUID.randomUUID())
                .expiresAt(fixedNow.minus(35, ChronoUnit.DAYS))
                .build());

        RefreshToken token2 = refreshTokenRepository.save(RefreshToken.builder()
                .userId(donor.getId())
                .tokenHash("hash_expired_2_" + UUID.randomUUID())
                .expiresAt(fixedNow.minus(32, ChronoUnit.DAYS))
                .replacedBy(token1.getId())
                .build());

        RefreshToken activeToken = refreshTokenRepository.save(RefreshToken.builder()
                .userId(donor.getId())
                .tokenHash("hash_active_" + UUID.randomUUID())
                .expiresAt(fixedNow.plus(5, ChronoUnit.DAYS))
                .build());

        int processed = refreshTokenCleanupJob.processExpiredRefreshTokens(fixedNow);
        assertThat(processed).isGreaterThanOrEqualTo(2);

        assertThat(refreshTokenRepository.findById(token1.getId())).isEmpty();
        assertThat(refreshTokenRepository.findById(token2.getId())).isEmpty();
        assertThat(refreshTokenRepository.findById(activeToken.getId())).isPresent();
    }
}
