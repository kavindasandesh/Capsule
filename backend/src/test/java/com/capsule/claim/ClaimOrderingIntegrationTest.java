package com.capsule.claim;

import com.capsule.domain.*;
import com.capsule.dto.ClaimResponse;
import com.capsule.dto.DonorClaimResponse;
import com.capsule.dto.PageResponse;
import com.capsule.repository.*;
import com.capsule.security.JwtService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ClaimOrderingIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_claim_ordering_test")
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
        registry.add("capsule.storage.path", () -> "./target/test-storage-claim-ordering");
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
    private MedicineCatalog cvd02;
    private MedicineCatalog cvd12;

    private User createUniqueUser(String prefix, UserRole role, DonorType donorType) {
        String rand = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return userRepository.save(User.builder()
                .email(prefix.toLowerCase() + "_" + rand + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .fullName(prefix + " User " + rand)
                .phone("077" + rand.substring(0, 7))
                .nicNumber("19" + rand + "00")
                .role(role)
                .donorType(donorType)
                .pharmacyName(donorType == DonorType.PHARMACY ? "Ordering Pharmacy " + rand : null)
                .verificationStatus(VerificationStatus.APPROVED)
                .district("Kandy")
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
        donor = createUniqueUser("Donor", UserRole.DONOR, DonorType.PHARMACY);

        cvd02 = catalogRepository.findByCode("CVD-02").orElseThrow();
        cvd12 = catalogRepository.findByCode("CVD-12").orElseThrow();
    }

    private Prescription createPrescription(boolean urgent) {
        return prescriptionRepository.save(Prescription.builder()
                .patientId(patient.getId())
                .status("APPROVED")
                .issuedDate(LocalDate.now().minusDays(3))
                .validUntil(LocalDate.now().plusDays(30))
                .urgent(urgent)
                .build());
    }

    private PrescriptionItem createItem(Prescription rx, MedicineCatalog catalog) {
        return prescriptionItemRepository.save(PrescriptionItem.builder()
                .prescription(rx)
                .catalogId(catalog.getId())
                .dosageForm(DosageForm.TABLET)
                .strengthValue(BigDecimal.valueOf(500.0))
                .strengthUnit("MG")
                .quantity(100)
                .quantityUnit(QuantityUnit.TABLET)
                .build());
    }

    private Listing createListing(MedicineCatalog catalog) {
        return listingRepository.save(Listing.builder()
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
                .batchNumber("BATCH-ORD")
                .packagingSealed(true)
                .build());
    }

    @Test
    @DisplayName("Admin pending claims queue: ordered urgent first, then oldest (urgent DESC, createdAt ASC)")
    void testAdminPendingClaimsOrderedUrgentFirstThenOldest() throws Exception {
        Listing listing = createListing(cvd02);

        // 1. Non-urgent prescription created first
        Prescription rxNonUrgent1 = createPrescription(false);
        PrescriptionItem item1 = createItem(rxNonUrgent1, cvd02);
        Claim claimNonUrgent1 = claimRepository.save(Claim.builder()
                .prescriptionItem(item1)
                .listing(listing)
                .patient(patient)
                .quantityRequested(10)
                .status(ClaimStatus.REQUESTED)
                .build());

        Thread.sleep(50);

        // 2. Urgent prescription created second
        Prescription rxUrgent1 = createPrescription(true);
        PrescriptionItem item2 = createItem(rxUrgent1, cvd02);
        Claim claimUrgent1 = claimRepository.save(Claim.builder()
                .prescriptionItem(item2)
                .listing(listing)
                .patient(patient)
                .quantityRequested(10)
                .status(ClaimStatus.REQUESTED)
                .build());

        Thread.sleep(50);

        // 3. Urgent prescription created third
        Prescription rxUrgent2 = createPrescription(true);
        PrescriptionItem item3 = createItem(rxUrgent2, cvd02);
        Claim claimUrgent2 = claimRepository.save(Claim.builder()
                .prescriptionItem(item3)
                .listing(listing)
                .patient(patient)
                .quantityRequested(10)
                .status(ClaimStatus.REQUESTED)
                .build());

        Thread.sleep(50);

        // 4. Non-urgent prescription created fourth
        Prescription rxNonUrgent2 = createPrescription(false);
        PrescriptionItem item4 = createItem(rxNonUrgent2, cvd02);
        Claim claimNonUrgent2 = claimRepository.save(Claim.builder()
                .prescriptionItem(item4)
                .listing(listing)
                .patient(patient)
                .quantityRequested(10)
                .status(ClaimStatus.REQUESTED)
                .build());

        String adminToken = jwtService.generateAccessToken(admin);

        MvcResult result = mockMvc.perform(get("/api/v1/admin/claims/pending")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        PageResponse<ClaimResponse> page = objectMapper.readValue(
                result.getResponse().getContentAsString(),
                new TypeReference<>() {});

        assertThat(page.getContent()).hasSize(4);
        // Urgent first (urgent1 older than urgent2), then non-urgent (nonUrgent1 older than nonUrgent2)
        assertThat(page.getContent().get(0).getId()).isEqualTo(claimUrgent1.getId());
        assertThat(page.getContent().get(1).getId()).isEqualTo(claimUrgent2.getId());
        assertThat(page.getContent().get(2).getId()).isEqualTo(claimNonUrgent1.getId());
        assertThat(page.getContent().get(3).getId()).isEqualTo(claimNonUrgent2.getId());
    }

    @Test
    @DisplayName("Donor requests queue: ordered urgent first, then oldest (urgent DESC, createdAt ASC)")
    void testDonorRequestsOrderedUrgentFirstThenOldest() throws Exception {
        Listing listing = createListing(cvd02);

        Prescription rxNonUrgent = createPrescription(false);
        PrescriptionItem item1 = createItem(rxNonUrgent, cvd02);
        Claim claimNonUrgent = claimRepository.save(Claim.builder()
                .prescriptionItem(item1)
                .listing(listing)
                .patient(patient)
                .quantityRequested(10)
                .status(ClaimStatus.REQUESTED)
                .build());

        Thread.sleep(50);

        Prescription rxUrgent = createPrescription(true);
        PrescriptionItem item2 = createItem(rxUrgent, cvd02);
        Claim claimUrgent = claimRepository.save(Claim.builder()
                .prescriptionItem(item2)
                .listing(listing)
                .patient(patient)
                .quantityRequested(10)
                .status(ClaimStatus.REQUESTED)
                .build());

        String donorToken = jwtService.generateAccessToken(donor);

        MvcResult result = mockMvc.perform(get("/api/v1/donor/requests")
                        .header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk())
                .andReturn();

        PageResponse<DonorClaimResponse> page = objectMapper.readValue(
                result.getResponse().getContentAsString(),
                new TypeReference<>() {});

        assertThat(page.getContent()).hasSize(2);
        assertThat(page.getContent().get(0).getId()).isEqualTo(claimUrgent.getId());
        assertThat(page.getContent().get(1).getId()).isEqualTo(claimNonUrgent.getId());
    }

    @Test
    @DisplayName("Admin claim detail: shows both sides and NMRA UNKNOWN and Class D warnings")
    void testAdminClaimDetailShowsBothSidesAndNmraAndClassDWarnings() throws Exception {
        Listing listingClassD = createListing(cvd12); // CVD-12 is Class D and NMRA UNKNOWN
        Prescription rx = createPrescription(true);
        PrescriptionItem item = createItem(rx, cvd12);

        Claim claim = claimRepository.save(Claim.builder()
                .prescriptionItem(item)
                .listing(listingClassD)
                .patient(patient)
                .quantityRequested(15)
                .status(ClaimStatus.REQUESTED)
                .build());

        String adminToken = jwtService.generateAccessToken(admin);

        mockMvc.perform(get("/api/v1/admin/claims/" + claim.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                // Patient side
                .andExpect(jsonPath("$.patientId").value(patient.getId().toString()))
                .andExpect(jsonPath("$.patientPublicAlias").value(patient.getPublicAlias()))
                .andExpect(jsonPath("$.prescriptionStatus").value("APPROVED"))
                .andExpect(jsonPath("$.prescriptionUrgent").value(true))
                // Donor side
                .andExpect(jsonPath("$.donorId").value(donor.getId().toString()))
                .andExpect(jsonPath("$.donorType").value("PHARMACY"))
                .andExpect(jsonPath("$.donorDistrict").value("Kandy"))
                .andExpect(jsonPath("$.pharmacyName").value(donor.getPharmacyName()))
                .andExpect(jsonPath("$.donorVerificationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.donorBlocked").value(false))
                // Warnings
                .andExpect(jsonPath("$.warnings").isArray())
                .andExpect(jsonPath("$.warnings[0]").value("NMRA registration status is UNKNOWN"))
                .andExpect(jsonPath("$.warnings[1]").value("Class D medicine requires clinical supervision"));
    }
}
