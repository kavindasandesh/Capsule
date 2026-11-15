package com.capsule.claim;

import com.capsule.domain.*;
import com.capsule.dto.CreateClaimRequest;
import com.capsule.repository.*;
import com.capsule.security.JwtService;
import com.capsule.security.UserPrincipal;
import com.capsule.service.AdminClaimService;
import com.capsule.service.ClaimService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
class ClaimConcurrencyTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_concurrency_test")
            .withUsername("capsule_user")
            .withPassword("capsule_pass");

    private static final String TEST_JWT_SECRET = "capsule-super-secure-jwt-secret-key-32-bytes-long-min!";
    private static final String TEST_FILE_KEY = "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=";

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("capsule.security.jwt.secret", () -> TEST_JWT_SECRET);
        registry.add("capsule.security.file-encryption-key", () -> TEST_FILE_KEY);
        registry.add("capsule.storage.path", () -> "./target/test-storage-concurrency");
        registry.add("capsule.listing.handover-buffer-days", () -> 14);
    }

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PrescriptionRepository prescriptionRepository;

    @Autowired
    private PrescriptionItemRepository prescriptionItemRepository;

    @Autowired
    private ListingRepository listingRepository;

    @Autowired
    private ClaimRepository claimRepository;

    @Autowired
    private MedicineCatalogRepository catalogRepository;

    @Autowired
    private AdminClaimService adminClaimService;

    @Autowired
    private ClaimService claimService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User donor;
    private User admin;
    private MedicineCatalog catalog;

    @BeforeEach
    void setUp() {
        claimRepository.deleteAll();
        listingRepository.deleteAll();
        prescriptionItemRepository.deleteAll();
        prescriptionRepository.deleteAll();

        String dId = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        donor = userRepository.save(User.builder()
                .email("donor_cc_" + dId + "@test.lk")
                .passwordHash(passwordEncoder.encode("Pass123!"))
                .fullName("Concurrency Donor")
                .phone("07" + dId)
                .nicNumber("19" + dId + "00")
                .role(UserRole.DONOR)
                .donorType(DonorType.INDIVIDUAL)
                .verificationStatus(VerificationStatus.APPROVED)
                .district("Colombo")
                .publicAlias("DN-" + dId.toUpperCase())
                .build());

        String aId = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        admin = userRepository.save(User.builder()
                .email("admin_cc_" + aId + "@test.lk")
                .passwordHash(passwordEncoder.encode("Pass123!"))
                .fullName("Concurrency Admin")
                .phone("07" + aId)
                .nicNumber("19" + aId + "00")
                .role(UserRole.ADMIN)
                .verificationStatus(VerificationStatus.APPROVED)
                .publicAlias("AD-" + aId.toUpperCase())
                .build());

        catalog = catalogRepository.findByCode("CVD-02").orElseThrow();
    }

    private User createPatient(String alias) {
        String rand = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return userRepository.save(User.builder()
                .email("patient_" + rand + "@test.lk")
                .passwordHash(passwordEncoder.encode("Pass123!"))
                .fullName("Patient " + alias)
                .phone("07" + rand)
                .nicNumber("19" + rand + "00")
                .role(UserRole.PATIENT)
                .verificationStatus(VerificationStatus.APPROVED)
                .district("Colombo")
                .publicAlias("PT-" + rand.toUpperCase())
                .build());
    }

    @Test
    @DisplayName("Concurrency: competing approvals with demand > unreserved; reserved never exceeds total")
    void testCompetingApprovalsNeverExceedAvailableQuantity() throws Exception {
        // Listing with total 100 units
        Listing listing = listingRepository.save(Listing.builder()
                .donor(donor)
                .catalog(catalog)
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(500.0))
                .strengthUnit("MG")
                .quantityUnit(QuantityUnit.TABLET)
                .quantityTotal(100)
                .quantityReserved(0)
                .quantityHandedOver(0)
                .expiryDate(LocalDate.now().plusMonths(6))
                .status(ListingStatus.APPROVED)
                .listingType(ListingType.DONATE)
                .batchNumber("BATCH-CONC-1")
                .packagingSealed(true)
                .build());

        // 4 patients each request 40 units (Total demand = 160, capacity = 100)
        List<Claim> claims = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            User p = createPatient("PT-C" + i);
            Prescription rx = prescriptionRepository.save(Prescription.builder()
                    .patientId(p.getId())
                    .status("APPROVED")
                    .issuedDate(LocalDate.now().minusDays(1))
                    .validUntil(LocalDate.now().plusDays(30))
                    
                    .build());

            PrescriptionItem item = prescriptionItemRepository.save(PrescriptionItem.builder()
                    .prescription(rx)
                    .catalogId(catalog.getId())
                    .dosageForm(DosageForm.TABLET)
                    .strengthValue(BigDecimal.valueOf(500.0))
                    .strengthUnit("MG")
                    .quantity(40)
                    .quantityUnit(QuantityUnit.TABLET)
                    .build());

            claims.add(claimRepository.save(Claim.builder()
                    .prescriptionItem(item)
                    .listing(listing)
                    .patient(p)
                    .quantityRequested(40)
                    .status(ClaimStatus.REQUESTED)
                    .build()));
        }

        // Fire 4 concurrent approval threads simultaneously using CountDownLatch
        int threadCount = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        for (Claim c : claims) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    adminClaimService.approveClaim(c.getId(), "Approved under concurrency", admin.getId());
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    failCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        boolean completed = doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(completed).isTrue();
        // Since capacity is 100 and each claim is 40: exactly 2 can fit (2 * 40 = 80 <= 100).
        // The 3rd would need 120 > 100 and must fail.
        assertThat(successCount.get()).isEqualTo(2);
        assertThat(failCount.get()).isEqualTo(2);

        Listing updated = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(updated.getQuantityReserved()).isEqualTo(80);
        assertThat(updated.getQuantityReserved()).isLessThanOrEqualTo(updated.getQuantityTotal());
    }

    @Test
    @DisplayName("Concurrency: same claim approved twice at once; exactly one succeeds")
    void testSameClaimApprovedTwiceExactlyOneSucceeds() throws Exception {
        Listing listing = listingRepository.save(Listing.builder()
                .donor(donor)
                .catalog(catalog)
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(500.0))
                .strengthUnit("MG")
                .quantityUnit(QuantityUnit.TABLET)
                .quantityTotal(100)
                .quantityReserved(0)
                .quantityHandedOver(0)
                .expiryDate(LocalDate.now().plusMonths(6))
                .status(ListingStatus.APPROVED)
                .listingType(ListingType.DONATE)
                .batchNumber("BATCH-CONC-2")
                .packagingSealed(true)
                .build());

        User p = createPatient("PT-TWICE");
        Prescription rx = prescriptionRepository.save(Prescription.builder()
                .patientId(p.getId())
                .status("APPROVED")
                .issuedDate(LocalDate.now().minusDays(1))
                .validUntil(LocalDate.now().plusDays(30))
                
                .build());

        PrescriptionItem item = prescriptionItemRepository.save(PrescriptionItem.builder()
                .prescription(rx)
                .catalogId(catalog.getId())
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(500.0))
                .strengthUnit("MG")
                .quantity(50)
                .quantityUnit(QuantityUnit.TABLET)
                .build());

        Claim claim = claimRepository.save(Claim.builder()
                .prescriptionItem(item)
                .listing(listing)
                .patient(p)
                .quantityRequested(50)
                .status(ClaimStatus.REQUESTED)
                .build());

        int threadCount = 2;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    adminClaimService.approveClaim(claim.getId(), "Concurrent approval", admin.getId());
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    failCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await(5, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(failCount.get()).isEqualTo(1);

        Listing updated = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(updated.getQuantityReserved()).isEqualTo(50);
    }

    @Test
    @DisplayName("Concurrency: both parties confirm handover simultaneously; completes exactly once")
    void testBothPartiesConfirmHandoverSimultaneously() throws Exception {
        Listing listing = listingRepository.save(Listing.builder()
                .donor(donor)
                .catalog(catalog)
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(500.0))
                .strengthUnit("MG")
                .quantityUnit(QuantityUnit.TABLET)
                .quantityTotal(100)
                .quantityReserved(30)
                .quantityHandedOver(0)
                .expiryDate(LocalDate.now().plusMonths(6))
                .status(ListingStatus.APPROVED)
                .listingType(ListingType.DONATE)
                .batchNumber("BATCH-CONC-3")
                .packagingSealed(true)
                .build());

        User p = createPatient("PT-BOTH");
        Prescription rx = prescriptionRepository.save(Prescription.builder()
                .patientId(p.getId())
                .status("APPROVED")
                .issuedDate(LocalDate.now().minusDays(1))
                .validUntil(LocalDate.now().plusDays(30))
                
                .build());

        PrescriptionItem item = prescriptionItemRepository.save(PrescriptionItem.builder()
                .prescription(rx)
                .catalogId(catalog.getId())
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(500.0))
                .strengthUnit("MG")
                .quantity(30)
                .quantityUnit(QuantityUnit.TABLET)
                .build());

        Claim claim = claimRepository.save(Claim.builder()
                .prescriptionItem(item)
                .listing(listing)
                .patient(p)
                .quantityRequested(30)
                .status(ClaimStatus.HANDOVER_ARRANGED)
                .handoverNote("Meet at clinic")
                .handoverArrangedAt(Instant.now())
                .build());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(2);

        // Thread 1: patient confirms
        executor.submit(() -> {
            try {
                startLatch.await();
                claimService.confirmHandoverByParty(claim.getId(), p.getId());
            } catch (Exception ignored) {
            } finally {
                doneLatch.countDown();
            }
        });

        // Thread 2: donor confirms
        executor.submit(() -> {
            try {
                startLatch.await();
                claimService.confirmHandoverByParty(claim.getId(), donor.getId());
            } catch (Exception ignored) {
            } finally {
                doneLatch.countDown();
            }
        });

        startLatch.countDown();
        doneLatch.await(5, TimeUnit.SECONDS);
        executor.shutdown();

        Claim completed = claimRepository.findById(claim.getId()).orElseThrow();
        assertThat(completed.getStatus()).isEqualTo(ClaimStatus.COMPLETED);
        assertThat(completed.getPatientConfirmedAt()).isNotNull();
        assertThat(completed.getDonorConfirmedAt()).isNotNull();

        Listing updated = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(updated.getQuantityReserved()).isEqualTo(0);
        assertThat(updated.getQuantityHandedOver()).isEqualTo(30);
    }
}
