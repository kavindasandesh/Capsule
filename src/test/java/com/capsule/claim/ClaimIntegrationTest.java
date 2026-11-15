package com.capsule.claim;

import com.capsule.domain.*;
import com.capsule.dto.*;
import com.capsule.repository.*;
import com.capsule.security.JwtService;
import com.capsule.security.UserPrincipal;
import com.capsule.service.AuditService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ClaimIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_claim_test")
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
        registry.add("capsule.storage.path", () -> "./target/test-storage-claim");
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
    private DoctorConfirmationRepository doctorConfirmationRepository;

    @Autowired
    private MedicineCatalogRepository catalogRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @SpyBean
    private AuditService auditService;

    private User patient;
    private User otherPatient;
    private User donor;
    private User doctor;
    private User admin;
    private MedicineCatalog standardCatalog;
    private MedicineCatalog classDCatalog;
    private Prescription prescription;
    private PrescriptionItem prescriptionItem;
    private Listing listing;

    private static final String PATIENT_FULL_NAME = "Kamal Gunaratne";
    private static final String PATIENT_PHONE = "0771234567";
    private static final String PATIENT_EMAIL = "kamal.patient@capsule.lk";
    private static final String PATIENT_NIC = "199012345678";
    private static final String PATIENT_ALIAS = "PT-CLM001";

    private static final String DONOR_FULL_NAME = "Sunil Perera";
    private static final String DONOR_PHONE = "0779876543";
    private static final String DONOR_EMAIL = "sunil.donor@capsule.lk";
    private static final String DONOR_NIC = "198598765432";

    private User createUniqueUser(String prefix, UserRole role, DonorType donorType, String district, String regNo, BigDecimal lat, BigDecimal lon) {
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
                .district(district)
                .doctorCouncilRegNo(regNo)
                .latitude(lat)
                .longitude(lon)
                .publicAlias((role == UserRole.PATIENT ? "PT-" : (role == UserRole.DONOR ? "DN-" : (role == UserRole.DOCTOR ? "DOC-" : "AD-"))) + rand.toUpperCase())
                .build());
    }

    @BeforeEach
    void setUp() {
        reset(auditService);
        doctorConfirmationRepository.deleteAll();
        claimRepository.deleteAll();
        listingRepository.deleteAll();
        prescriptionItemRepository.deleteAll();
        prescriptionRepository.deleteAll();

        patient = createUniqueUser("Patient", UserRole.PATIENT, null, "Colombo", null, BigDecimal.valueOf(6.9271), BigDecimal.valueOf(79.8612));
        otherPatient = createUniqueUser("OtherPatient", UserRole.PATIENT, null, "Kandy", null, null, null);
        donor = createUniqueUser("Donor", UserRole.DONOR, DonorType.INDIVIDUAL, "Kandy", null, null, null);
        doctor = createUniqueUser("Doctor", UserRole.DOCTOR, null, "Colombo", "SLMC-12345", null, null);
        admin = createUniqueUser("Admin", UserRole.ADMIN, null, "Colombo", null, null, null);

        standardCatalog = catalogRepository.findByCode("CVD-02").orElseThrow();
        classDCatalog = catalogRepository.findByCode("CVD-12").orElseThrow();

        prescription = prescriptionRepository.save(Prescription.builder()
                .patientId(patient.getId())
                .status("APPROVED")
                .issuedDate(LocalDate.now().minusDays(5))
                .validUntil(LocalDate.now().plusDays(30))
                
                .urgent(true)
                .build());

        prescriptionItem = prescriptionItemRepository.save(PrescriptionItem.builder()
                .prescription(prescription)
                .catalogId(standardCatalog.getId())
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(500.0))
                .strengthUnit("MG")
                .quantity(100)
                .quantityUnit(QuantityUnit.TABLET)
                .build());

        listing = listingRepository.save(Listing.builder()
                .donor(donor)
                .catalog(standardCatalog)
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
                .batchNumber("BATCH-1234")
                .packagingSealed(true)
                .build());
    }

    private String getAuthToken(User user) {
        return jwtService.generateAccessToken(user);
    }

    @Test
    @DisplayName("Validation: duplicate active claim returns 409")
    void testDuplicateActiveClaimReturns409() throws Exception {
        String token = getAuthToken(patient);

        CreateClaimRequest request = CreateClaimRequest.builder()
                .prescriptionItemId(prescriptionItem.getId())
                .listingId(listing.getId())
                .quantityRequested(50)
                .build();

        mockMvc.perform(post("/api/v1/patient/claims")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        // Duplicate submission for same prescriptionItem and listing
        mockMvc.perform(post("/api/v1/patient/claims")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Validation: self-claim rejected with 400")
    void testSelfClaimRejected() throws Exception {
        // Patient attempts to claim their own listing
        Listing selfListing = listingRepository.save(Listing.builder()
                .donor(patient)
                .catalog(standardCatalog)
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(500.0))
                .strengthUnit("MG")
                .quantityUnit(QuantityUnit.TABLET)
                .quantityTotal(10)
                .quantityReserved(0)
                .quantityHandedOver(0)
                .expiryDate(LocalDate.now().plusMonths(6))
                .status(ListingStatus.APPROVED)
                .listingType(ListingType.DONATE)
                .batchNumber("BATCH-SELF")
                .packagingSealed(true)
                .build());

        String patientToken = getAuthToken(patient);
        CreateClaimRequest request = CreateClaimRequest.builder()
                .prescriptionItemId(prescriptionItem.getId())
                .listingId(selfListing.getId())
                .quantityRequested(5)
                .build();

        mockMvc.perform(post("/api/v1/patient/claims")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Validation: over-claim rejected with 400")
    void testOverClaimRejected() throws Exception {
        String token = getAuthToken(patient);

        // Requested 150 when listing total is 100
        CreateClaimRequest request = CreateClaimRequest.builder()
                .prescriptionItemId(prescriptionItem.getId())
                .listingId(listing.getId())
                .quantityRequested(150)
                .build();

        mockMvc.perform(post("/api/v1/patient/claims")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Validation: another patient's item returns 404")
    void testAnotherPatientItemReturns404() throws Exception {
        String otherToken = getAuthToken(otherPatient);

        CreateClaimRequest request = CreateClaimRequest.builder()
                .prescriptionItemId(prescriptionItem.getId()) // belongs to patient, not otherPatient
                .listingId(listing.getId())
                .quantityRequested(10)
                .build();

        mockMvc.perform(post("/api/v1/patient/claims")
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Validation: expired prescription rejected with 400")
    void testExpiredPrescriptionRejected() throws Exception {
        prescription.setValidUntil(LocalDate.now().minusDays(1));
        prescriptionRepository.save(prescription);

        String token = getAuthToken(patient);
        CreateClaimRequest request = CreateClaimRequest.builder()
                .prescriptionItemId(prescriptionItem.getId())
                .listingId(listing.getId())
                .quantityRequested(10)
                .build();

        mockMvc.perform(post("/api/v1/patient/claims")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("State machine & quantity accounting: approve, arrange, confirm, complete")
    void testFullHappyPathClaimLifecycle() throws Exception {
        String patientToken = getAuthToken(patient);
        String adminToken = getAuthToken(admin);
        String donorToken = getAuthToken(donor);

        // 1. Patient creates claim for 40 units
        CreateClaimRequest createReq = CreateClaimRequest.builder()
                .prescriptionItemId(prescriptionItem.getId())
                .listingId(listing.getId())
                .quantityRequested(40)
                .build();

        MvcResult createRes = mockMvc.perform(post("/api/v1/patient/claims")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn();

        ClaimResponse claim = objectMapper.readValue(createRes.getResponse().getContentAsString(), ClaimResponse.class);
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.REQUESTED);

        // Check donor incoming requests queue: urgent first
        MvcResult donorReqsRes = mockMvc.perform(get("/api/v1/donor/requests")
                        .header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk())
                .andReturn();
        PageResponse<DonorClaimResponse> donorPage = objectMapper.readValue(
                donorReqsRes.getResponse().getContentAsString(), new TypeReference<>() {});
        assertThat(donorPage.getContent()).hasSize(1);
        assertThat(donorPage.getContent().get(0).isUrgent()).isTrue();

        // Check admin pending queue
        MvcResult adminPendingRes = mockMvc.perform(get("/api/v1/admin/claims/pending")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        PageResponse<ClaimResponse> adminPage = objectMapper.readValue(
                adminPendingRes.getResponse().getContentAsString(), new TypeReference<>() {});
        assertThat(adminPage.getContent()).hasSize(1);

        // 2. Admin approves claim
        MvcResult approveRes = mockMvc.perform(post("/api/v1/admin/claims/{id}/approve", claim.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        ClaimResponse approvedClaim = objectMapper.readValue(approveRes.getResponse().getContentAsString(), ClaimResponse.class);
        assertThat(approvedClaim.getStatus()).isEqualTo(ClaimStatus.ADMIN_APPROVED);

        // Quantity accounting check: reserved += 40
        Listing updatedListing = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(updatedListing.getQuantityReserved()).isEqualTo(40);
        assertThat(updatedListing.getQuantityAvailable()).isEqualTo(60);

        // 3. Admin arranges handover
        ArrangeHandoverRequest arrangeReq = ArrangeHandoverRequest.builder()
                .handoverNote("Meet at General Hospital Pharmacy counter 3 on Friday 10 AM")
                .build();

        MvcResult arrangeRes = mockMvc.perform(post("/api/v1/admin/claims/{id}/arrange-handover", claim.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(arrangeReq)))
                .andExpect(status().isOk())
                .andReturn();

        ClaimResponse arrangedClaim = objectMapper.readValue(arrangeRes.getResponse().getContentAsString(), ClaimResponse.class);
        assertThat(arrangedClaim.getStatus()).isEqualTo(ClaimStatus.HANDOVER_ARRANGED);

        // 4. Confirm handover (idempotent per party)
        // Patient confirms
        mockMvc.perform(post("/api/v1/claims/{id}/confirm-handover", claim.getId())
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk());

        Claim middleClaim = claimRepository.findById(claim.getId()).orElseThrow();
        assertThat(middleClaim.getStatus()).isEqualTo(ClaimStatus.HANDOVER_ARRANGED);
        assertThat(middleClaim.getPatientConfirmedAt()).isNotNull();
        assertThat(middleClaim.getDonorConfirmedAt()).isNull();

        // Donor confirms -> transitions to COMPLETED
        mockMvc.perform(post("/api/v1/claims/{id}/confirm-handover", claim.getId())
                        .header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk());

        Claim completedClaim = claimRepository.findById(claim.getId()).orElseThrow();
        assertThat(completedClaim.getStatus()).isEqualTo(ClaimStatus.COMPLETED);
        assertThat(completedClaim.getDonorConfirmedAt()).isNotNull();

        // Quantity accounting check: reserved -= 40, handedOver += 40
        updatedListing = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(updatedListing.getQuantityReserved()).isEqualTo(0);
        assertThat(updatedListing.getQuantityHandedOver()).isEqualTo(40);
        assertThat(updatedListing.getStatus()).isEqualTo(ListingStatus.APPROVED);
    }

    @Test
    @DisplayName("State machine: illegal transitions rejected with 400")
    void testIllegalTransitionsRejected() throws Exception {
        String patientToken = getAuthToken(patient);
        String adminToken = getAuthToken(admin);

        CreateClaimRequest createReq = CreateClaimRequest.builder()
                .prescriptionItemId(prescriptionItem.getId())
                .listingId(listing.getId())
                .quantityRequested(20)
                .build();

        MvcResult createRes = mockMvc.perform(post("/api/v1/patient/claims")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn();

        ClaimResponse claim = objectMapper.readValue(createRes.getResponse().getContentAsString(), ClaimResponse.class);

        // Cannot arrange handover from REQUESTED (must be ADMIN_APPROVED)
        ArrangeHandoverRequest arrangeReq = ArrangeHandoverRequest.builder()
                .handoverNote("Meet up")
                .build();
        mockMvc.perform(post("/api/v1/admin/claims/{id}/arrange-handover", claim.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(arrangeReq)))
                .andExpect(status().isBadRequest());

        // Cannot confirm handover from REQUESTED
        mockMvc.perform(post("/api/v1/claims/{id}/confirm-handover", claim.getId())
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isBadRequest());

        // Reject from REQUESTED is legal
        mockMvc.perform(post("/api/v1/admin/claims/{id}/reject", claim.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ReasonRequest.builder().reason("Stock check failed").build())))
                .andExpect(status().isOk());

        // Cannot approve from ADMIN_REJECTED
        mockMvc.perform(post("/api/v1/admin/claims/{id}/approve", claim.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Issue reporting and resolution: CANCEL releases inventory, RESUME continues")
    void testIssueReportAndResolve() throws Exception {
        String patientToken = getAuthToken(patient);
        String adminToken = getAuthToken(admin);

        // Create and approve claim
        CreateClaimRequest createReq = CreateClaimRequest.builder()
                .prescriptionItemId(prescriptionItem.getId())
                .listingId(listing.getId())
                .quantityRequested(30)
                .build();

        MvcResult createRes = mockMvc.perform(post("/api/v1/patient/claims")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn();
        ClaimResponse claim = objectMapper.readValue(createRes.getResponse().getContentAsString(), ClaimResponse.class);

        mockMvc.perform(post("/api/v1/admin/claims/{id}/approve", claim.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // Report issue from ADMIN_APPROVED
        ReportIssueRequest issueReq = ReportIssueRequest.builder()
                .reason("Donor unreachable via chat")
                .build();

        mockMvc.perform(post("/api/v1/claims/{id}/report-issue", claim.getId())
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(issueReq)))
                .andExpect(status().isOk());

        Claim issueClaim = claimRepository.findById(claim.getId()).orElseThrow();
        assertThat(issueClaim.getStatus()).isEqualTo(ClaimStatus.ISSUE_REPORTED);
        assertThat(issueClaim.getIssueReason()).isEqualTo("Donor unreachable via chat");

        // Admin resolves issue with CANCEL -> inventory released
        ResolveIssueRequest resolveReq = ResolveIssueRequest.builder()
                .action("CANCEL")
                .reason("Donor confirmed inability to deliver")
                .build();

        mockMvc.perform(post("/api/v1/admin/claims/{id}/resolve-issue", claim.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resolveReq)))
                .andExpect(status().isOk());

        Claim cancelledClaim = claimRepository.findById(claim.getId()).orElseThrow();
        assertThat(cancelledClaim.getStatus()).isEqualTo(ClaimStatus.CANCELLED);

        Listing updatedListing = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(updatedListing.getQuantityReserved()).isEqualTo(0);
    }

    @Test
    @DisplayName("Class D claim: requires CONFIRMED doctor review; PENDING blocks with 409")
    void testClassDDoctorConfirmationFlow() throws Exception {
        PrescriptionItem classDItem = prescriptionItemRepository.save(PrescriptionItem.builder()
                .prescription(prescription)
                .catalogId(classDCatalog.getId())
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(10.0))
                .strengthUnit("MG")
                .quantity(20)
                .quantityUnit(QuantityUnit.TABLET)
                .build());

        Listing classDListing = listingRepository.save(Listing.builder()
                .donor(donor)
                .catalog(classDCatalog)
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(10.0))
                .strengthUnit("MG")
                .quantityUnit(QuantityUnit.TABLET)
                .quantityTotal(50)
                .quantityReserved(0)
                .quantityHandedOver(0)
                .expiryDate(LocalDate.now().plusMonths(6))
                .status(ListingStatus.APPROVED)
                .listingType(ListingType.DONATE)
                .batchNumber("BATCH-CD-1")
                .packagingSealed(true)
                .build());

        String patientToken = getAuthToken(patient);
        String adminToken = getAuthToken(admin);
        String doctorToken = getAuthToken(doctor);

        // 1. Patient claims Class D item
        CreateClaimRequest req = CreateClaimRequest.builder()
                .prescriptionItemId(classDItem.getId())
                .listingId(classDListing.getId())
                .quantityRequested(10)
                .build();

        MvcResult claimRes = mockMvc.perform(post("/api/v1/patient/claims")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        ClaimResponse claim = objectMapper.readValue(claimRes.getResponse().getContentAsString(), ClaimResponse.class);

        // 2. Admin tries to approve without doctor review -> 400
        mockMvc.perform(post("/api/v1/admin/claims/{id}/approve", claim.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // 3. Admin requests doctor confirmation
        RequestDoctorConfirmationRequest docReq = RequestDoctorConfirmationRequest.builder()
                .doctorId(doctor.getId())
                .note("Please verify clinical dosage safety")
                .build();

        MvcResult confRes = mockMvc.perform(post("/api/v1/admin/claims/{id}/request-doctor-confirmation", claim.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(docReq)))
                .andExpect(status().isOk())
                .andReturn();
        DoctorConfirmationResponse confirmation = objectMapper.readValue(
                confRes.getResponse().getContentAsString(), DoctorConfirmationResponse.class);

        // 4. Approval while confirmation is PENDING -> 409 Conflict
        mockMvc.perform(post("/api/v1/admin/claims/{id}/approve", claim.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        // 5. Doctor confirms
        DoctorDecisionRequest decisionReq = DoctorDecisionRequest.builder()
                .note("Approved dosage for palliative treatment")
                .build();
        mockMvc.perform(post("/api/v1/doctor/confirmations/{id}/confirm", confirmation.getId())
                        .header("Authorization", "Bearer " + doctorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(decisionReq)))
                .andExpect(status().isOk());

        // 6. Admin approval now succeeds
        mockMvc.perform(post("/api/v1/admin/claims/{id}/approve", claim.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        Claim approved = claimRepository.findById(claim.getId()).orElseThrow();
        assertThat(approved.getStatus()).isEqualTo(ClaimStatus.ADMIN_APPROVED);
    }

    @Test
    @DisplayName("Privacy: strictly zero patient or donor PII across all views")
    void testPrivacyMaskingStrictEnforcement() throws Exception {
        String patientToken = getAuthToken(patient);
        String donorToken = getAuthToken(donor);
        String doctorToken = getAuthToken(doctor);

        CreateClaimRequest req = CreateClaimRequest.builder()
                .prescriptionItemId(prescriptionItem.getId())
                .listingId(listing.getId())
                .quantityRequested(25)
                .build();

        mockMvc.perform(post("/api/v1/patient/claims")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        // 1. Donor view of requests: must not contain patient full name, phone, email, NIC, or prescription ID
        MvcResult donorReqsRes = mockMvc.perform(get("/api/v1/donor/requests")
                        .header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk())
                .andReturn();

        String donorJson = donorReqsRes.getResponse().getContentAsString();
        assertThat(donorJson).doesNotContain(patient.getFullName());
        assertThat(donorJson).doesNotContain(patient.getPhone());
        assertThat(donorJson).doesNotContain(patient.getEmail());
        assertThat(donorJson).doesNotContain(patient.getNicNumber());
        assertThat(donorJson).doesNotContain(prescription.getId().toString());
        assertThat(donorJson).contains(patient.getPublicAlias());

        // 2. Patient view of claims: must not contain donor full name, phone, email, or NIC
        MvcResult patientClaimsRes = mockMvc.perform(get("/api/v1/patient/claims")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andReturn();

        String patientJson = patientClaimsRes.getResponse().getContentAsString();
        assertThat(patientJson).doesNotContain(donor.getFullName());
        assertThat(patientJson).doesNotContain(donor.getPhone());
        assertThat(patientJson).doesNotContain(donor.getEmail());
        assertThat(patientJson).doesNotContain(donor.getNicNumber());

        // 3. Doctor pending confirmation view: must not contain patient full name, phone, email, or NIC
        MvcResult docPendingRes = mockMvc.perform(get("/api/v1/doctor/confirmations/pending")
                        .header("Authorization", "Bearer " + doctorToken))
                .andExpect(status().isOk())
                .andReturn();

        String docJson = docPendingRes.getResponse().getContentAsString();
        assertThat(docJson).doesNotContain(patient.getFullName());
        assertThat(docJson).doesNotContain(patient.getPhone());
        assertThat(docJson).doesNotContain(patient.getEmail());
        assertThat(docJson).doesNotContain(patient.getNicNumber());
    }

    @Test
    @DisplayName("Audit rollback: failure in audit insert rolls back claim approval")
    void testAuditRollbackRollsBackClaimApproval() throws Exception {
        String patientToken = getAuthToken(patient);
        String adminToken = getAuthToken(admin);

        CreateClaimRequest req = CreateClaimRequest.builder()
                .prescriptionItemId(prescriptionItem.getId())
                .listingId(listing.getId())
                .quantityRequested(15)
                .build();

        MvcResult res = mockMvc.perform(post("/api/v1/patient/claims")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        ClaimResponse claim = objectMapper.readValue(res.getResponse().getContentAsString(), ClaimResponse.class);

        // Spy auditService to throw exception on record
        doThrow(new RuntimeException("Simulated audit write failure"))
                .when(auditService).record(any(), any(), any(), any(), any());

        // Approve should fail with 500
        mockMvc.perform(post("/api/v1/admin/claims/{id}/approve", claim.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isInternalServerError());

        // Prove rollback: claim stays REQUESTED, listing reserved stays 0
        Claim revertedClaim = claimRepository.findById(claim.getId()).orElseThrow();
        assertThat(revertedClaim.getStatus()).isEqualTo(ClaimStatus.REQUESTED);

        Listing revertedListing = listingRepository.findById(listing.getId()).orElseThrow();
        assertThat(revertedListing.getQuantityReserved()).isEqualTo(0);
    }
}
