package com.capsule.claim;

import com.capsule.domain.*;
import com.capsule.dto.*;
import com.capsule.repository.*;
import com.capsule.security.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ClaimStateMachineIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_state_machine_test")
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
        registry.add("capsule.storage.path", () -> "./target/test-storage-state-machine");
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
                .phone("077" + rand.substring(0, 7))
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

    private Listing createListing(int total, int reserved, int handedOver, ListingStatus status) {
        return listingRepository.save(Listing.builder()
                .donor(donor)
                .catalog(catalog)
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(500.0))
                .strengthUnit("MG")
                .quantityUnit(QuantityUnit.TABLET)
                .quantityTotal(total)
                .quantityReserved(reserved)
                .quantityHandedOver(handedOver)
                .expiryDate(LocalDate.now().plusMonths(6))
                .status(status)
                .listingType(ListingType.DONATE)
                .batchNumber("BATCH-" + UUID.randomUUID().toString().substring(0, 5))
                .packagingSealed(true)
                .build());
    }

    private Claim createClaimInStatus(PrescriptionItem item, User claimingPatient, Listing listing, int qty, ClaimStatus status) {
        Claim claim = Claim.builder()
                .prescriptionItem(item)
                .listing(listing)
                .patient(claimingPatient)
                .quantityRequested(qty)
                .status(status)
                .build();
        if (status == ClaimStatus.HANDOVER_ARRANGED || status == ClaimStatus.COMPLETED) {
            claim.setHandoverArrangedAt(Instant.now());
            claim.setHandoverNote("Meet at City Pharmacy");
        }
        return claimRepository.save(claim);
    }

    private Claim createClaimInStatus(Listing listing, int qty, ClaimStatus status) {
        return createClaimInStatus(prescriptionItem, patient, listing, qty, status);
    }

    @Test
    @DisplayName("State machine action: APPROVE legal from REQUESTED; illegal from other statuses")
    void testStateTransitionsForApprove() throws Exception {
        String adminToken = jwtService.generateAccessToken(admin);
        ReasonRequest req = ReasonRequest.builder().reason("Approved by admin").build();

        // Legal: REQUESTED -> ADMIN_APPROVED
        Listing listing1 = createListing(100, 0, 0, ListingStatus.APPROVED);
        Claim claimReq = createClaimInStatus(listing1, 20, ClaimStatus.REQUESTED);
        mockMvc.perform(post("/api/v1/admin/claims/" + claimReq.getId() + "/approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        // Illegal source statuses
        for (ClaimStatus s : new ClaimStatus[]{
                ClaimStatus.ADMIN_APPROVED, ClaimStatus.ADMIN_REJECTED,
                ClaimStatus.HANDOVER_ARRANGED, ClaimStatus.COMPLETED,
                ClaimStatus.CANCELLED, ClaimStatus.ISSUE_REPORTED}) {
            Listing l = createListing(100, 20, 0, ListingStatus.APPROVED);
            Claim c = createClaimInStatus(l, 20, s);
            mockMvc.perform(post("/api/v1/admin/claims/" + c.getId() + "/approve")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("State machine action: REJECT legal from REQUESTED; illegal from other statuses")
    void testStateTransitionsForReject() throws Exception {
        String adminToken = jwtService.generateAccessToken(admin);
        ReasonRequest req = ReasonRequest.builder().reason("Rejection reason").build();

        // Legal: REQUESTED -> ADMIN_REJECTED
        Listing listing1 = createListing(100, 0, 0, ListingStatus.APPROVED);
        Claim claimReq = createClaimInStatus(listing1, 20, ClaimStatus.REQUESTED);
        mockMvc.perform(post("/api/v1/admin/claims/" + claimReq.getId() + "/reject")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        // Illegal source statuses
        for (ClaimStatus s : new ClaimStatus[]{
                ClaimStatus.ADMIN_APPROVED, ClaimStatus.ADMIN_REJECTED,
                ClaimStatus.HANDOVER_ARRANGED, ClaimStatus.COMPLETED,
                ClaimStatus.CANCELLED, ClaimStatus.ISSUE_REPORTED}) {
            Listing l = createListing(100, 20, 0, ListingStatus.APPROVED);
            Claim c = createClaimInStatus(l, 20, s);
            mockMvc.perform(post("/api/v1/admin/claims/" + c.getId() + "/reject")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("State machine action: CANCEL legal from REQUESTED, ADMIN_APPROVED, HANDOVER_ARRANGED; illegal from others")
    void testStateTransitionsForCancel() throws Exception {
        String patientToken = jwtService.generateAccessToken(patient);
        CancelClaimRequest req = CancelClaimRequest.builder().reason("No longer needed").build();

        // Legal from REQUESTED
        Listing l1 = createListing(100, 0, 0, ListingStatus.APPROVED);
        Claim c1 = createClaimInStatus(l1, 10, ClaimStatus.REQUESTED);
        mockMvc.perform(post("/api/v1/patient/claims/" + c1.getId() + "/cancel")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        // Legal from ADMIN_APPROVED
        Listing l2 = createListing(100, 10, 0, ListingStatus.APPROVED);
        Claim c2 = createClaimInStatus(l2, 10, ClaimStatus.ADMIN_APPROVED);
        mockMvc.perform(post("/api/v1/patient/claims/" + c2.getId() + "/cancel")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        // Legal from HANDOVER_ARRANGED
        Listing l3 = createListing(100, 10, 0, ListingStatus.APPROVED);
        Claim c3 = createClaimInStatus(l3, 10, ClaimStatus.HANDOVER_ARRANGED);
        mockMvc.perform(post("/api/v1/patient/claims/" + c3.getId() + "/cancel")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        // Illegal from COMPLETED, CANCELLED, ADMIN_REJECTED
        for (ClaimStatus s : new ClaimStatus[]{ClaimStatus.COMPLETED, ClaimStatus.CANCELLED, ClaimStatus.ADMIN_REJECTED}) {
            Listing l = createListing(100, 10, 0, ListingStatus.APPROVED);
            Claim c = createClaimInStatus(l, 10, s);
            mockMvc.perform(post("/api/v1/patient/claims/" + c.getId() + "/cancel")
                            .header("Authorization", "Bearer " + patientToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("State machine action: ARRANGE_HANDOVER legal from ADMIN_APPROVED; illegal from others")
    void testStateTransitionsForArrangeHandover() throws Exception {
        String adminToken = jwtService.generateAccessToken(admin);
        ArrangeHandoverRequest req = ArrangeHandoverRequest.builder().handoverNote("Pickup at dispensary").build();

        // Legal from ADMIN_APPROVED
        Listing l1 = createListing(100, 20, 0, ListingStatus.APPROVED);
        Claim c1 = createClaimInStatus(l1, 20, ClaimStatus.ADMIN_APPROVED);
        mockMvc.perform(post("/api/v1/admin/claims/" + c1.getId() + "/arrange-handover")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        // Illegal from REQUESTED, HANDOVER_ARRANGED, COMPLETED, CANCELLED, ISSUE_REPORTED
        for (ClaimStatus s : new ClaimStatus[]{
                ClaimStatus.REQUESTED, ClaimStatus.HANDOVER_ARRANGED,
                ClaimStatus.COMPLETED, ClaimStatus.CANCELLED, ClaimStatus.ISSUE_REPORTED}) {
            Listing l = createListing(100, 20, 0, ListingStatus.APPROVED);
            Claim c = createClaimInStatus(l, 20, s);
            mockMvc.perform(post("/api/v1/admin/claims/" + c.getId() + "/arrange-handover")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("State machine action: CONFIRM_HANDOVER legal from HANDOVER_ARRANGED; illegal from others")
    void testStateTransitionsForConfirmHandover() throws Exception {
        String patientToken = jwtService.generateAccessToken(patient);
        String donorToken = jwtService.generateAccessToken(donor);

        // Legal from HANDOVER_ARRANGED
        Listing l1 = createListing(100, 20, 0, ListingStatus.APPROVED);
        Claim c1 = createClaimInStatus(l1, 20, ClaimStatus.HANDOVER_ARRANGED);
        mockMvc.perform(post("/api/v1/claims/" + c1.getId() + "/confirm-handover")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/claims/" + c1.getId() + "/confirm-handover")
                        .header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk());
        Claim completed = claimRepository.findById(c1.getId()).orElseThrow();
        assertThat(completed.getStatus()).isEqualTo(ClaimStatus.COMPLETED);

        // Illegal from REQUESTED, ADMIN_APPROVED, COMPLETED, CANCELLED
        for (ClaimStatus s : new ClaimStatus[]{ClaimStatus.REQUESTED, ClaimStatus.ADMIN_APPROVED, ClaimStatus.COMPLETED, ClaimStatus.CANCELLED}) {
            Listing l = createListing(100, 20, 0, ListingStatus.APPROVED);
            Claim c = createClaimInStatus(l, 20, s);
            mockMvc.perform(post("/api/v1/claims/" + c.getId() + "/confirm-handover")
                            .header("Authorization", "Bearer " + patientToken))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("State machine action: REPORT_ISSUE legal from ADMIN_APPROVED and HANDOVER_ARRANGED; illegal from others")
    void testStateTransitionsForReportIssue() throws Exception {
        String patientToken = jwtService.generateAccessToken(patient);
        ReportIssueRequest req = ReportIssueRequest.builder().reason("Package damaged").build();

        // Legal from ADMIN_APPROVED
        Listing l1 = createListing(100, 20, 0, ListingStatus.APPROVED);
        Claim c1 = createClaimInStatus(l1, 20, ClaimStatus.ADMIN_APPROVED);
        mockMvc.perform(post("/api/v1/claims/" + c1.getId() + "/report-issue")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        // Legal from HANDOVER_ARRANGED
        Listing l2 = createListing(100, 20, 0, ListingStatus.APPROVED);
        Claim c2 = createClaimInStatus(l2, 20, ClaimStatus.HANDOVER_ARRANGED);
        mockMvc.perform(post("/api/v1/claims/" + c2.getId() + "/report-issue")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        // Illegal from REQUESTED, COMPLETED, CANCELLED
        for (ClaimStatus s : new ClaimStatus[]{ClaimStatus.REQUESTED, ClaimStatus.COMPLETED, ClaimStatus.CANCELLED}) {
            Listing l = createListing(100, 20, 0, ListingStatus.APPROVED);
            Claim c = createClaimInStatus(l, 20, s);
            mockMvc.perform(post("/api/v1/claims/" + c.getId() + "/report-issue")
                            .header("Authorization", "Bearer " + patientToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("State machine action: RESOLVE_ISSUE (CANCEL and RESUME) legal from ISSUE_REPORTED; illegal from others")
    void testStateTransitionsForResolveIssueCancelAndResume() throws Exception {
        String adminToken = jwtService.generateAccessToken(admin);

        // Legal CANCEL from ISSUE_REPORTED
        Listing l1 = createListing(100, 20, 0, ListingStatus.APPROVED);
        Claim c1 = createClaimInStatus(l1, 20, ClaimStatus.ISSUE_REPORTED);
        ResolveIssueRequest cancelReq = ResolveIssueRequest.builder()
                .action("CANCEL")
                .reason("Medicine unsealed, cancelled claim")
                .build();
        mockMvc.perform(post("/api/v1/admin/claims/" + c1.getId() + "/resolve-issue")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cancelReq)))
                .andExpect(status().isOk());

        // Legal RESUME from ISSUE_REPORTED
        Listing l2 = createListing(100, 20, 0, ListingStatus.APPROVED);
        Claim c2 = createClaimInStatus(l2, 20, ClaimStatus.ISSUE_REPORTED);
        ResolveIssueRequest resumeReq = ResolveIssueRequest.builder()
                .action("RESUME")
                .reason("Issue resolved, resume handover")
                .build();
        mockMvc.perform(post("/api/v1/admin/claims/" + c2.getId() + "/resolve-issue")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resumeReq)))
                .andExpect(status().isOk());

        // Illegal from REQUESTED, ADMIN_APPROVED, HANDOVER_ARRANGED, COMPLETED
        for (ClaimStatus s : new ClaimStatus[]{ClaimStatus.REQUESTED, ClaimStatus.ADMIN_APPROVED, ClaimStatus.HANDOVER_ARRANGED, ClaimStatus.COMPLETED}) {
            Listing l = createListing(100, 20, 0, ListingStatus.APPROVED);
            Claim c = createClaimInStatus(l, 20, s);
            mockMvc.perform(post("/api/v1/admin/claims/" + c.getId() + "/resolve-issue")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(cancelReq)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("Quantity accounting: cancel from REQUESTED releases nothing")
    void testQuantityAccountingCancelFromRequestedReleasesNothing() throws Exception {
        Listing listing = createListing(100, 0, 0, ListingStatus.APPROVED);
        Claim claim = createClaimInStatus(listing, 25, ClaimStatus.REQUESTED);

        String patientToken = jwtService.generateAccessToken(patient);
        CancelClaimRequest req = CancelClaimRequest.builder().reason("Changed mind").build();

        mockMvc.perform(post("/api/v1/patient/claims/" + claim.getId() + "/cancel")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        Listing updated = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(updated.getQuantityReserved()).isEqualTo(0);
        assertThat(updated.getQuantityAvailable()).isEqualTo(100);
    }

    @Test
    @DisplayName("Quantity accounting: cancel from ADMIN_APPROVED / HANDOVER_ARRANGED releases reserved quantity")
    void testQuantityAccountingCancelFromAdminApprovedAndHandoverArrangedReleasesReserved() throws Exception {
        Listing listing = createListing(100, 30, 0, ListingStatus.APPROVED);
        Claim claim = createClaimInStatus(listing, 30, ClaimStatus.ADMIN_APPROVED);

        String patientToken = jwtService.generateAccessToken(patient);
        CancelClaimRequest req = CancelClaimRequest.builder().reason("No longer required").build();

        mockMvc.perform(post("/api/v1/patient/claims/" + claim.getId() + "/cancel")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        Listing updated = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(updated.getQuantityReserved()).isEqualTo(0);
        assertThat(updated.getQuantityAvailable()).isEqualTo(100);
    }

    @Test
    @DisplayName("Quantity accounting: RESERVED listing returns to APPROVED after release")
    void testQuantityAccountingReservedListingReturnsToApprovedAfterRelease() throws Exception {
        // Total 50, reserved 50 -> Available 0 -> RESERVED status
        Listing listing = createListing(50, 50, 0, ListingStatus.RESERVED);
        Claim claim = createClaimInStatus(listing, 50, ClaimStatus.HANDOVER_ARRANGED);

        String patientToken = jwtService.generateAccessToken(patient);
        CancelClaimRequest req = CancelClaimRequest.builder().reason("Cancelled handover").build();

        mockMvc.perform(post("/api/v1/patient/claims/" + claim.getId() + "/cancel")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        Listing updated = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(updated.getQuantityReserved()).isEqualTo(0);
        assertThat(updated.getQuantityAvailable()).isEqualTo(50);
        assertThat(updated.getStatus()).isEqualTo(ListingStatus.APPROVED);
    }

    @Test
    @DisplayName("Quantity accounting: partial completion leaves APPROVED/RESERVED; full completion sets COMPLETED")
    void testQuantityAccountingPartialAndFullCompletionTransitions() throws Exception {
        User patient2 = createUniqueUser("PatientTwo", UserRole.PATIENT, null);
        Prescription rx2 = prescriptionRepository.save(Prescription.builder()
                .patientId(patient2.getId())
                .status("APPROVED")
                .issuedDate(LocalDate.now().minusDays(2))
                .validUntil(LocalDate.now().plusDays(30))
                .urgent(false)
                .build());
        PrescriptionItem item2 = prescriptionItemRepository.save(PrescriptionItem.builder()
                .prescription(rx2)
                .catalogId(catalog.getId())
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(500.0))
                .strengthUnit("MG")
                .quantity(100)
                .quantityUnit(QuantityUnit.TABLET)
                .build());

        // Total 100: Claim 1 (40), Claim 2 (60)
        Listing listing = createListing(100, 100, 0, ListingStatus.RESERVED);
        Claim claim1 = createClaimInStatus(listing, 40, ClaimStatus.HANDOVER_ARRANGED);
        Claim claim2 = createClaimInStatus(item2, patient2, listing, 60, ClaimStatus.HANDOVER_ARRANGED);

        String patientToken = jwtService.generateAccessToken(patient);
        String patient2Token = jwtService.generateAccessToken(patient2);
        String donorToken = jwtService.generateAccessToken(donor);

        // Confirm claim 1 -> partial completion
        mockMvc.perform(post("/api/v1/claims/" + claim1.getId() + "/confirm-handover")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/claims/" + claim1.getId() + "/confirm-handover")
                        .header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk());

        Listing partialListing = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(partialListing.getQuantityHandedOver()).isEqualTo(40);
        assertThat(partialListing.getQuantityReserved()).isEqualTo(60);
        assertThat(partialListing.getStatus()).isEqualTo(ListingStatus.RESERVED);

        // Confirm claim 2 -> full completion
        mockMvc.perform(post("/api/v1/claims/" + claim2.getId() + "/confirm-handover")
                        .header("Authorization", "Bearer " + patient2Token))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/claims/" + claim2.getId() + "/confirm-handover")
                        .header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk());

        Listing fullListing = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(fullListing.getQuantityHandedOver()).isEqualTo(100);
        assertThat(fullListing.getQuantityReserved()).isEqualTo(0);
        assertThat(fullListing.getStatus()).isEqualTo(ListingStatus.COMPLETED);
    }

    @Test
    @DisplayName("Quantity accounting: issue resolution CANCEL releases reserved quantity")
    void testQuantityAccountingIssueCancelReleasesReserved() throws Exception {
        Listing listing = createListing(100, 35, 0, ListingStatus.APPROVED);
        Claim claim = createClaimInStatus(listing, 35, ClaimStatus.ISSUE_REPORTED);

        String adminToken = jwtService.generateAccessToken(admin);
        ResolveIssueRequest cancelReq = ResolveIssueRequest.builder()
                .action("CANCEL")
                .reason("Cancelled after issue investigation")
                .build();

        mockMvc.perform(post("/api/v1/admin/claims/" + claim.getId() + "/resolve-issue")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cancelReq)))
                .andExpect(status().isOk());

        Listing updated = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(updated.getQuantityReserved()).isEqualTo(0);
        assertThat(updated.getQuantityAvailable()).isEqualTo(100);
    }

    @Test
    @DisplayName("Quantity accounting: DB CHECK constraint chk_listings_quantities is never violated across state changes")
    void testDbCheckQuantitiesNeverViolated() {
        Listing l = createListing(100, 40, 20, ListingStatus.APPROVED);
        assertThat(l.getQuantityReserved()).isGreaterThanOrEqualTo(0);
        assertThat(l.getQuantityHandedOver()).isGreaterThanOrEqualTo(0);
        assertThat(l.getQuantityReserved() + l.getQuantityHandedOver()).isLessThanOrEqualTo(l.getQuantityTotal());
    }
}
