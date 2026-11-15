package com.capsule.admin;

import com.capsule.domain.*;
import com.capsule.dto.ReasonRequest;
import com.capsule.repository.*;
import com.capsule.security.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AdminBlockCascadeIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_block_cascade_test")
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
        registry.add("capsule.storage.path", () -> "./target/test-storage-block-cascade");
        registry.add("capsule.listing.handover-buffer-days", () -> 14);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    private NotificationRepository notificationRepository;

    @Autowired
    private MedicineCatalogRepository catalogRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User admin;
    private User patient;
    private User donor;
    private MedicineCatalog catalog;
    private Prescription prescription;
    private PrescriptionItem prescriptionItem;

    private User createUniqueUser(String prefix, UserRole role, DonorType donorType) {
        String rand = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return userRepository.save(User.builder()
                .email(prefix.toLowerCase() + "_" + rand + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .fullName(prefix + " Person " + rand)
                .phone("07" + rand)
                .nicNumber("19" + rand + "00")
                .role(role)
                .donorType(donorType)
                .verificationStatus(VerificationStatus.APPROVED)
                .district("Colombo")
                .publicAlias((role == UserRole.PATIENT ? "PT-" : (role == UserRole.DONOR ? "DN-" : "AD-")) + rand.toUpperCase())
                .build());
    }

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        claimRepository.deleteAll();
        listingRepository.deleteAll();
        prescriptionItemRepository.deleteAll();
        prescriptionRepository.deleteAll();

        admin = createUniqueUser("Admin", UserRole.ADMIN, null);
        patient = createUniqueUser("Patient", UserRole.PATIENT, null);
        donor = createUniqueUser("Donor", UserRole.DONOR, DonorType.INDIVIDUAL);

        catalog = catalogRepository.findByCode("CVD-02").orElseThrow();

        prescription = prescriptionRepository.save(Prescription.builder()
                .patientId(patient.getId())
                .status("APPROVED")
                .issuedDate(LocalDate.now().minusDays(2))
                .validUntil(LocalDate.now().plusDays(30))
                .urgent(false)
                .build());

        prescriptionItem = prescriptionItemRepository.save(PrescriptionItem.builder()
                .prescription(prescription)
                .catalogId(catalog.getId())
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(500.0))
                .strengthUnit("MG")
                .quantity(100)
                .quantityUnit(QuantityUnit.TABLET)
                .build());
    }

    private Listing createListing(User donorUser, int total, int reserved) {
        return listingRepository.save(Listing.builder()
                .donor(donorUser)
                .catalog(catalog)
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(500.0))
                .strengthUnit("MG")
                .quantityUnit(QuantityUnit.TABLET)
                .quantityTotal(total)
                .quantityReserved(reserved)
                .quantityHandedOver(0)
                .expiryDate(LocalDate.now().plusMonths(6))
                .status(ListingStatus.APPROVED)
                .listingType(ListingType.DONATE)
                .batchNumber("BATCH-" + UUID.randomUUID().toString().substring(0, 5))
                .packagingSealed(true)
                .build());
    }

    @Test
    @DisplayName("Block patient: cancels their REQUESTED claims and notifies donor with patient public alias only")
    void testBlockPatientCancelsPendingRequestedClaimsAndNotifiesDonorWithAliasOnly() throws Exception {
        Listing listing = createListing(donor, 100, 0);

        Claim claim = claimRepository.save(Claim.builder()
                .prescriptionItem(prescriptionItem)
                .listing(listing)
                .patient(patient)
                .quantityRequested(20)
                .status(ClaimStatus.REQUESTED)
                .build());

        String adminToken = jwtService.generateAccessToken(admin);
        ReasonRequest blockReason = ReasonRequest.builder().reason("Violation of terms").build();

        mockMvc.perform(post("/api/v1/admin/users/" + patient.getId() + "/block")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blockReason)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(true));

        Claim updatedClaim = claimRepository.findById(claim.getId()).orElseThrow();
        assertThat(updatedClaim.getStatus()).isEqualTo(ClaimStatus.CANCELLED);
        assertThat(updatedClaim.getCancelledBy()).isEqualTo(admin.getId());
        assertThat(updatedClaim.getCancelReason()).contains("Violation of terms");

        // Listing quantity reserved remains 0
        Listing updatedListing = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(updatedListing.getQuantityReserved()).isEqualTo(0);
        assertThat(updatedListing.getQuantityAvailable()).isEqualTo(100);

        // Check donor notification
        List<Notification> donorNotifs = notificationRepository.findByUserIdOrderByCreatedAtDesc(donor.getId(), PageRequest.of(0, 50)).getContent();
        assertThat(donorNotifs).isNotEmpty();
        Notification cancelNotif = donorNotifs.stream()
                .filter(n -> "CLAIM_CANCELLED".equals(n.getType()))
                .findFirst().orElseThrow();
        assertThat(cancelNotif.getMessage()).contains(patient.getPublicAlias());
        assertThat(cancelNotif.getMessage()).doesNotContain(patient.getFullName());
        assertThat(cancelNotif.getMessage()).doesNotContain(patient.getEmail());
        assertThat(cancelNotif.getMessage()).doesNotContain(patient.getPhone());
        assertThat(cancelNotif.getMessage()).doesNotContain(patient.getNicNumber());
    }

    @Test
    @DisplayName("Block donor: cancels REQUESTED claims against their listings and notifies patient with medicine name")
    void testBlockDonorCancelsPendingRequestedClaimsAgainstTheirListings() throws Exception {
        Listing listing = createListing(donor, 100, 0);

        Claim claim = claimRepository.save(Claim.builder()
                .prescriptionItem(prescriptionItem)
                .listing(listing)
                .patient(patient)
                .quantityRequested(30)
                .status(ClaimStatus.REQUESTED)
                .build());

        String adminToken = jwtService.generateAccessToken(admin);
        ReasonRequest blockReason = ReasonRequest.builder().reason("Counterfeit medicine report").build();

        mockMvc.perform(post("/api/v1/admin/users/" + donor.getId() + "/block")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blockReason)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(true));

        Claim updatedClaim = claimRepository.findById(claim.getId()).orElseThrow();
        assertThat(updatedClaim.getStatus()).isEqualTo(ClaimStatus.CANCELLED);
        assertThat(updatedClaim.getCancelledBy()).isEqualTo(admin.getId());

        Listing updatedListing = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(updatedListing.getQuantityReserved()).isEqualTo(0);

        // Check patient notification
        List<Notification> patientNotifs = notificationRepository.findByUserIdOrderByCreatedAtDesc(patient.getId(), PageRequest.of(0, 50)).getContent();
        assertThat(patientNotifs).isNotEmpty();
        Notification cancelNotif = patientNotifs.stream()
                .filter(n -> "CLAIM_CANCELLED".equals(n.getType()))
                .findFirst().orElseThrow();
        assertThat(cancelNotif.getMessage()).contains(catalog.getDisplayName());
        assertThat(cancelNotif.getMessage()).doesNotContain(donor.getFullName());
        assertThat(cancelNotif.getMessage()).doesNotContain(donor.getEmail());
    }

    @Test
    @DisplayName("Block user: converts ADMIN_APPROVED and HANDOVER_ARRANGED claims to ISSUE_REPORTED with consistent quantities")
    void testBlockUserConvertsActiveClaimsToIssueReportedAndPreservesQuantities() throws Exception {
        Listing listing1 = createListing(donor, 100, 20);
        Listing listing2 = createListing(donor, 100, 30);

        Claim claim1 = claimRepository.save(Claim.builder()
                .prescriptionItem(prescriptionItem)
                .listing(listing1)
                .patient(patient)
                .quantityRequested(20)
                .status(ClaimStatus.ADMIN_APPROVED)
                .build());

        Claim claim2 = claimRepository.save(Claim.builder()
                .prescriptionItem(prescriptionItem)
                .listing(listing2)
                .patient(patient)
                .quantityRequested(30)
                .status(ClaimStatus.HANDOVER_ARRANGED)
                .build());

        String adminToken = jwtService.generateAccessToken(admin);
        ReasonRequest blockReason = ReasonRequest.builder().reason("Suspicious activities").build();

        mockMvc.perform(post("/api/v1/admin/users/" + patient.getId() + "/block")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blockReason)))
                .andExpect(status().isOk());

        Claim updated1 = claimRepository.findById(claim1.getId()).orElseThrow();
        Claim updated2 = claimRepository.findById(claim2.getId()).orElseThrow();

        assertThat(updated1.getStatus()).isEqualTo(ClaimStatus.ISSUE_REPORTED);
        assertThat(updated1.getIssueReason()).contains("Suspicious activities");
        assertThat(updated1.getIssueReportedBy()).isEqualTo(admin.getId());

        assertThat(updated2.getStatus()).isEqualTo(ClaimStatus.ISSUE_REPORTED);
        assertThat(updated2.getIssueReason()).contains("Suspicious activities");
        assertThat(updated2.getIssueReportedBy()).isEqualTo(admin.getId());

        // Quantities remain reserved for admin resolution
        Listing rel1 = listingRepository.findById(listing1.getId()).orElseThrow();
        Listing rel2 = listingRepository.findById(listing2.getId()).orElseThrow();
        assertThat(rel1.getQuantityReserved()).isEqualTo(20);
        assertThat(rel2.getQuantityReserved()).isEqualTo(30);
    }

    @Test
    @DisplayName("Block donor: withdraws APPROVED listings with quantity_reserved == 0; keeps listings with reserved > 0")
    void testBlockDonorWithdrawsZeroReservedListingsAndKeepsPartiallyReservedListings() throws Exception {
        Listing listingZeroReserved = createListing(donor, 50, 0);
        Listing listingWithReserved = createListing(donor, 50, 20);

        String adminToken = jwtService.generateAccessToken(admin);
        ReasonRequest blockReason = ReasonRequest.builder().reason("Regulatory action").build();

        mockMvc.perform(post("/api/v1/admin/users/" + donor.getId() + "/block")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blockReason)))
                .andExpect(status().isOk());

        Listing updatedZero = listingRepository.findById(listingZeroReserved.getId()).orElseThrow();
        Listing updatedReserved = listingRepository.findById(listingWithReserved.getId()).orElseThrow();

        assertThat(updatedZero.getStatus()).isEqualTo(ListingStatus.WITHDRAWN);
        assertThat(updatedReserved.getStatus()).isEqualTo(ListingStatus.APPROVED);
        assertThat(updatedReserved.getQuantityReserved()).isEqualTo(20);
    }
}
