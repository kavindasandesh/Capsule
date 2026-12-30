package com.capsule.jobs;

import com.capsule.domain.*;
import com.capsule.repository.*;
import com.capsule.service.AdminClaimService;
import com.capsule.service.ClaimService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("dev")
class ScheduledJobsConcurrencyTest {

    @Autowired private AdminClaimService adminClaimService;
    @Autowired private ClaimService claimService;
    @Autowired private StaleClaimRequestJob staleClaimRequestJob;
    @Autowired private ListingRepository listingRepository;
    @Autowired private ClaimRepository claimRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private MedicineCatalogRepository catalogRepository;
    @Autowired private PrescriptionRepository prescriptionRepository;
    @Autowired private PrescriptionItemRepository prescriptionItemRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private static User admin;
    private static User donor;
    private static User patient;
    private static MedicineCatalog catalogMed;

    @BeforeEach
    void setUp() {
        if (admin == null) {
            admin = userRepository.findByEmail("admin_concurrency_job@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("admin_concurrency_job@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("Job Admin")
                            .role(UserRole.ADMIN)
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            donor = userRepository.findByEmail("donor_concurrency_job@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("donor_concurrency_job@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("Job Donor")
                            .role(UserRole.DONOR)
                            .donorType(DonorType.INDIVIDUAL)
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            patient = userRepository.findByEmail("patient_concurrency_job@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("patient_concurrency_job@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("Job Patient")
                            .role(UserRole.PATIENT)
                            .publicAlias("PT-JOB-CONC")
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            catalogMed = catalogRepository.findByCode("CVD-04").orElseThrow();
        }
    }

    @Test
    @DisplayName("Concurrency: REQUESTED claim times out while admin approves it -> exactly one wins, quantities consistent")
    void testClaimTimeoutVsAdminApproveConcurrency() throws Exception {
        // Setup listing with quantityTotal = 10, quantityReserved = 0
        Listing listing = Listing.builder()
                .donor(donor)
                .catalog(catalogMed)
                .dosageForm(DosageForm.TABLET)
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("MG")
                .quantityUnit(QuantityUnit.TABLET)
                .quantityTotal(10)
                .quantityReserved(0)
                .quantityHandedOver(0)
                .expiryDate(LocalDate.now().plusMonths(6))
                .status(ListingStatus.APPROVED)
                .listingType(ListingType.DONATE)
                .build();
        listing = listingRepository.save(listing);
        listing.setCreatedAt(Instant.now().minus(10, ChronoUnit.DAYS));
        listing = listingRepository.save(listing);

        // Setup prescription & item
        Prescription rx = Prescription.builder()
                .patientId(patient.getId())
                .issuedDate(LocalDate.now().minusDays(5))
                .validUntil(LocalDate.now().plusMonths(3))
                .status("APPROVED")
                .build();
        rx = prescriptionRepository.save(rx);
        rx.setCreatedAt(Instant.now().minus(8, ChronoUnit.DAYS));
        rx = prescriptionRepository.save(rx);

        PrescriptionItem pi = prescriptionItemRepository.save(PrescriptionItem.builder()
                .prescription(rx)
                .catalogId(catalogMed.getId())
                .dosageForm(DosageForm.TABLET)
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("MG")
                .quantity(10)
                .quantityUnit(QuantityUnit.TABLET)
                .build());

        // Claim in REQUESTED status, 8 days old (stale)
        Claim claim = Claim.builder()
                .prescriptionItem(pi)
                .listing(listing)
                .patient(patient)
                .quantityRequested(10)
                .status(ClaimStatus.REQUESTED)
                .build();
        claim = claimRepository.save(claim);
        claim.setCreatedAt(Instant.now().minus(8, ChronoUnit.DAYS));
        claim = claimRepository.save(claim);

        UUID claimId = claim.getId();
        UUID adminId = admin.getId();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneGate = new CountDownLatch(2);

        AtomicInteger approveSuccess = new AtomicInteger(0);
        AtomicInteger timeoutSuccess = new AtomicInteger(0);

        // Thread 1: Admin approve
        executor.submit(() -> {
            try {
                startGate.await();
                adminClaimService.approveClaim(claimId, "Admin approval", adminId);
                approveSuccess.incrementAndGet();
            } catch (Exception ignored) {
            } finally {
                doneGate.countDown();
            }
        });

        // Thread 2: Stale timeout job
        executor.submit(() -> {
            try {
                startGate.await();
                claimService.cancelClaim(claimId, null, "SYSTEM: request timed out");
                timeoutSuccess.incrementAndGet();
            } catch (Exception ignored) {
            } finally {
                doneGate.countDown();
            }
        });

        startGate.countDown();
        boolean completedInTime = doneGate.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(completedInTime).isTrue();

        // Exactly one action must succeed!
        int totalSuccess = approveSuccess.get() + timeoutSuccess.get();
        assertThat(totalSuccess).isEqualTo(1);

        Claim reloadedClaim = claimRepository.findById(claimId).orElseThrow();
        Listing reloadedListing = listingRepository.findById(listing.getId()).orElseThrow();

        if (approveSuccess.get() == 1) {
            assertThat(reloadedClaim.getStatus()).isEqualTo(ClaimStatus.ADMIN_APPROVED);
            assertThat(reloadedListing.getQuantityReserved()).isEqualTo(10);
            assertThat(reloadedListing.getStatus()).isEqualTo(ListingStatus.RESERVED);
        } else {
            assertThat(reloadedClaim.getStatus()).isEqualTo(ClaimStatus.CANCELLED);
            assertThat(reloadedClaim.getCancelReason()).isEqualTo("SYSTEM: request timed out");
            assertThat(reloadedListing.getQuantityReserved()).isEqualTo(0);
            assertThat(reloadedListing.getStatus()).isEqualTo(ListingStatus.APPROVED);
        }

        // Quantities must stay 100% consistent
        assertThat(reloadedListing.getQuantityTotal())
                .isEqualTo(reloadedListing.getQuantityReserved() + reloadedListing.getQuantityAvailable());
    }
}
