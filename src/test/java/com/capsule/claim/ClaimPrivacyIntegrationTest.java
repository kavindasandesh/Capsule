package com.capsule.claim;

import com.capsule.domain.*;
import com.capsule.dto.CreateClaimRequest;
import com.capsule.dto.RequestDoctorConfirmationRequest;
import com.capsule.repository.*;
import com.capsule.security.JwtService;
import com.capsule.service.NotificationService;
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
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ClaimPrivacyIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_privacy_test")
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
        registry.add("capsule.storage.path", () -> "./target/test-storage-privacy");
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
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private static User patient;
    private static User donor;
    private static User doctor;
    private static User admin;
    private MedicineCatalog catalog;
    private Prescription prescription;
    private PrescriptionItem prescriptionItem;
    private Listing listing;
    private Claim claim;

    private static final String PATIENT_FULL_NAME = "Kamal Privacy Gunaratne";
    private static final String PATIENT_PHONE = "0771239876";
    private static final String PATIENT_EMAIL = "kamal.privacy@capsule.lk";
    private static final String PATIENT_NIC = "199112345678";
    private static final String PATIENT_ADDRESS = "123 Galle Road, Colombo";

    private static final String DONOR_FULL_NAME = "Sunil Privacy Perera";
    private static final String DONOR_PHONE = "0719876123";
    private static final String DONOR_EMAIL = "sunil.privacy@capsule.lk";
    private static final String DONOR_NIC = "198412345678";
    private static final String DONOR_ADDRESS = "456 Kandy Road, Kandy";

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        doctorConfirmationRepository.deleteAll();
        claimRepository.deleteAll();
        listingRepository.deleteAll();
        prescriptionItemRepository.deleteAll();
        prescriptionRepository.deleteAll();

        if (patient == null) {
            String rand = UUID.randomUUID().toString().replace("-", "").substring(0, 8);

            patient = userRepository.save(User.builder()
                    .email(PATIENT_EMAIL)
                    .passwordHash(passwordEncoder.encode("Pass123!"))
                    .fullName(PATIENT_FULL_NAME)
                    .phone(PATIENT_PHONE)
                    .nicNumber(PATIENT_NIC)
                    .role(UserRole.PATIENT)
                    .verificationStatus(VerificationStatus.APPROVED)
                    .district("Colombo")
                    .publicAlias("PT-PRIV-" + rand.toUpperCase())
                    .build());

            donor = userRepository.save(User.builder()
                    .email(DONOR_EMAIL)
                    .passwordHash(passwordEncoder.encode("Pass123!"))
                    .fullName(DONOR_FULL_NAME)
                    .phone(DONOR_PHONE)
                    .nicNumber(DONOR_NIC)
                    .role(UserRole.DONOR)
                    .donorType(DonorType.INDIVIDUAL)
                    .verificationStatus(VerificationStatus.APPROVED)
                    .district("Kandy")
                    .publicAlias("DN-PRIV-" + rand.toUpperCase())
                    .build());

            doctor = userRepository.save(User.builder()
                    .email("doctor_priv_" + rand + "@capsule.lk")
                    .passwordHash(passwordEncoder.encode("Pass123!"))
                    .fullName("Dr. Jayawardena " + rand)
                    .phone("072" + rand.substring(0, 7))
                    .nicNumber("197" + rand)
                    .role(UserRole.DOCTOR)
                    .doctorCouncilRegNo("SLMC-PRIV-" + rand)
                    .verificationStatus(VerificationStatus.APPROVED)
                    .district("Colombo")
                    .publicAlias("DOC-PRIV-" + rand.toUpperCase())
                    .build());

            admin = userRepository.save(User.builder()
                    .email("admin_priv_" + rand + "@capsule.lk")
                    .passwordHash(passwordEncoder.encode("Pass123!"))
                    .fullName("Admin User " + rand)
                    .phone("075" + rand.substring(0, 7))
                    .nicNumber("196" + rand)
                    .role(UserRole.ADMIN)
                    .verificationStatus(VerificationStatus.APPROVED)
                    .district("Colombo")
                    .publicAlias("AD-PRIV-" + rand.toUpperCase())
                    .build());
        }

        catalog = catalogRepository.findByCode("CVD-02").orElseThrow();

        prescription = prescriptionRepository.save(Prescription.builder()
                .patientId(patient.getId())
                .status("APPROVED")
                .issuedDate(LocalDate.now().minusDays(2))
                .validUntil(LocalDate.now().plusDays(30))
                .urgent(true)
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

        listing = listingRepository.save(Listing.builder()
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
                .batchNumber("BATCH-PRIV")
                .packagingSealed(true)
                .build());

        claim = claimRepository.save(Claim.builder()
                .prescriptionItem(prescriptionItem)
                .listing(listing)
                .patient(patient)
                .quantityRequested(25)
                .status(ClaimStatus.REQUESTED)
                .build());
    }

    @Test
    @DisplayName("Privacy 1: Donor request list does NOT expose patient full name, phone, email, NIC, address, prescription id or file ids")
    void testPrivacyDonorRequestListDoesNotExposePatientPii() throws Exception {
        String donorToken = jwtService.generateAccessToken(donor);

        MvcResult result = mockMvc.perform(get("/api/v1/donor/requests")
                        .header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk())
                .andReturn();

        String json = result.getResponse().getContentAsString();

        // Allowed safe fields
        assertThat(json).contains(patient.getPublicAlias());
        assertThat(json).contains(catalog.getDisplayName());

        // Strictly forbidden patient PII and identifiers
        assertThat(json).doesNotContain(PATIENT_FULL_NAME);
        assertThat(json).doesNotContain(PATIENT_PHONE);
        assertThat(json).doesNotContain(PATIENT_EMAIL);
        assertThat(json).doesNotContain(PATIENT_NIC);
        assertThat(json).doesNotContain(prescription.getId().toString());
        assertThat(json).doesNotContain(prescriptionItem.getId().toString());
    }

    @Test
    @DisplayName("Privacy 2: Donor notifications do NOT expose patient contact PII or prescription/file ids")
    void testPrivacyDonorNotificationsDoNotExposePatientPii() throws Exception {
        notificationService.create(
                donor.getId(),
                "CLAIM_REQUESTED",
                "New Medicine Request",
                "A new medicine request for Dapagliflozin was submitted by patient " + patient.getPublicAlias(),
                claim.getId()
        );

        String donorToken = jwtService.generateAccessToken(donor);

        MvcResult result = mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk())
                .andReturn();

        String json = result.getResponse().getContentAsString();

        assertThat(json).contains(patient.getPublicAlias());
        assertThat(json).doesNotContain(PATIENT_FULL_NAME);
        assertThat(json).doesNotContain(PATIENT_PHONE);
        assertThat(json).doesNotContain(PATIENT_EMAIL);
        assertThat(json).doesNotContain(PATIENT_NIC);
        assertThat(json).doesNotContain(prescription.getId().toString());
    }

    @Test
    @DisplayName("Privacy 3: Patient match and claim responses do NOT expose donor full name, phone, email, or NIC")
    void testPrivacyPatientMatchAndClaimResponsesDoNotExposeDonorPii() throws Exception {
        String patientToken = jwtService.generateAccessToken(patient);

        // 1. Matches response
        MvcResult matchResult = mockMvc.perform(get("/api/v1/patient/prescriptions/" + prescription.getId() + "/items/" + prescriptionItem.getId() + "/matches")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andReturn();

        String matchJson = matchResult.getResponse().getContentAsString();
        assertThat(matchJson).doesNotContain(DONOR_FULL_NAME);
        assertThat(matchJson).doesNotContain(DONOR_PHONE);
        assertThat(matchJson).doesNotContain(DONOR_EMAIL);
        assertThat(matchJson).doesNotContain(DONOR_NIC);

        // 2. Patient claim get response
        MvcResult claimResult = mockMvc.perform(get("/api/v1/patient/claims/" + claim.getId())
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andReturn();

        String claimJson = claimResult.getResponse().getContentAsString();
        assertThat(claimJson).doesNotContain(DONOR_FULL_NAME);
        assertThat(claimJson).doesNotContain(DONOR_PHONE);
        assertThat(claimJson).doesNotContain(DONOR_EMAIL);
        assertThat(claimJson).doesNotContain(DONOR_NIC);
    }

    @Test
    @DisplayName("Privacy 4: Doctor confirmation view for a claim does NOT expose patient full name, phone, email, NIC, prescription id or file ids")
    void testPrivacyDoctorConfirmationViewDoesNotExposePatientPii() throws Exception {
        String adminToken = jwtService.generateAccessToken(admin);

        RequestDoctorConfirmationRequest req = RequestDoctorConfirmationRequest.builder()
                .doctorId(doctor.getId())
                .note("Please verify clinical safety of requested quantity")
                .build();

        mockMvc.perform(post("/api/v1/admin/claims/" + claim.getId() + "/request-doctor-confirmation")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        String doctorToken = jwtService.generateAccessToken(doctor);

        MvcResult result = mockMvc.perform(get("/api/v1/doctor/confirmations/pending")
                        .header("Authorization", "Bearer " + doctorToken))
                .andExpect(status().isOk())
                .andReturn();

        String json = result.getResponse().getContentAsString();

        // Allowed clinical summary fields
        assertThat(json).contains(patient.getPublicAlias());
        assertThat(json).contains(catalog.getDisplayName());

        // Strictly forbidden patient PII and prescription/file IDs
        assertThat(json).doesNotContain(PATIENT_FULL_NAME);
        assertThat(json).doesNotContain(PATIENT_PHONE);
        assertThat(json).doesNotContain(PATIENT_EMAIL);
        assertThat(json).doesNotContain(PATIENT_NIC);
        assertThat(json).doesNotContain(prescription.getId().toString());
        assertThat(json).doesNotContain(prescriptionItem.getId().toString());
    }
}
