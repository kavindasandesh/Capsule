package com.capsule.matching;

import com.capsule.domain.*;
import com.capsule.dto.MatchedListingResponse;
import com.capsule.repository.*;
import com.capsule.security.JwtService;
import com.capsule.security.UserPrincipal;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MatchingIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_matching_test")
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
        registry.add("capsule.storage.path", () -> "./target/test-storage-matching");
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

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User patient;
    private User approvedDonor;
    private MedicineCatalog standardCatalog;
    private MedicineCatalog combinationCatalog;
    private Prescription prescription;
    private PrescriptionItem prescriptionItem;

    private User createUniqueUser(String prefix, UserRole role, DonorType donorType, String district, BigDecimal lat, BigDecimal lon, boolean blocked, VerificationStatus status) {
        String rand = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return userRepository.save(User.builder()
                .email(prefix.toLowerCase() + "_" + rand + "@test.lk")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .fullName(prefix + " User")
                .phone("07" + rand)
                .nicNumber("19" + rand + "00")
                .role(role)
                .donorType(donorType)
                .verificationStatus(status)
                .district(district)
                .latitude(lat)
                .longitude(lon)
                .isBlocked(blocked)
                .publicAlias((role == UserRole.PATIENT ? "PT-" : "DN-") + rand.toUpperCase())
                .build());
    }

    @BeforeEach
    void setUp() {
        claimRepository.deleteAll();
        listingRepository.deleteAll();
        prescriptionItemRepository.deleteAll();
        prescriptionRepository.deleteAll();

        // Colombo coordinates: 6.9271, 79.8612
        patient = createUniqueUser("Patient", UserRole.PATIENT, null, "Colombo",
                BigDecimal.valueOf(6.9271), BigDecimal.valueOf(79.8612), false, VerificationStatus.APPROVED);

        approvedDonor = createUniqueUser("Donor", UserRole.DONOR, DonorType.INDIVIDUAL, "Kandy",
                BigDecimal.valueOf(7.2906), BigDecimal.valueOf(80.6337), false, VerificationStatus.APPROVED);

        standardCatalog = catalogRepository.findByCode("CVD-02").orElseThrow();
        jdbcTemplate.update("INSERT INTO medicine_catalog_dosage_forms (id, catalog_id, dosage_form) VALUES (gen_random_uuid(), ?, 'CAPSULE') ON CONFLICT DO NOTHING", standardCatalog.getId());
        combinationCatalog = catalogRepository.findByCode("RAR-01").orElseThrow();

        prescription = prescriptionRepository.save(Prescription.builder()
                .patientId(patient.getId())
                .status("APPROVED")
                .issuedDate(LocalDate.now().minusDays(5))
                .validUntil(LocalDate.now().plusDays(30))
                .urgent(false)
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
    }

    private String getAuthToken(User user) {
        return jwtService.generateAccessToken(user);
    }

    private Listing createListing(User donor, MedicineCatalog catalog, DosageForm form,
                                  BigDecimal strengthVal, String strengthUnit, String strengthLabel,
                                  QuantityUnit qtyUnit, int total, int reserved, int handedOver,
                                  LocalDate expiry, ListingStatus status) {
        return listingRepository.save(Listing.builder()
                .donor(donor)
                .catalog(catalog)
                .dosageForm(form)
                .strengthValue(strengthVal)
                .strengthUnit(strengthUnit != null ? strengthUnit.toUpperCase() : null)
                .strengthLabel(strengthLabel)
                .quantityUnit(qtyUnit)
                .quantityTotal(total)
                .quantityReserved(reserved)
                .quantityHandedOver(handedOver)
                .expiryDate(expiry)
                .status(status)
                .listingType(ListingType.DONATE)
                .batchNumber("BATCH-" + UUID.randomUUID().toString().substring(0, 6))
                .packagingSealed(true)
                .build());
    }

    @Test
    @DisplayName("Eligibility rule: wrong strength excluded")
    void testWrongStrengthExcluded() throws Exception {
        // Prescribed: 500 mg. Listing: 250 mg
        createListing(approvedDonor, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(250.0), "mg", null,
                QuantityUnit.TABLET, 50, 0, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        String token = getAuthToken(patient);
        MvcResult result = mockMvc.perform(get("/api/v1/patient/prescriptions/{pId}/items/{itemId}/matches",
                        prescription.getId(), prescriptionItem.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        List<MatchedListingResponse> matches = objectMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});
        assertThat(matches).isEmpty();
    }

    @Test
    @DisplayName("Eligibility rule: wrong dosage form excluded")
    void testWrongFormExcluded() throws Exception {
        // Prescribed: TABLET. Listing: CAPSULE
        createListing(approvedDonor, standardCatalog, DosageForm.CAPSULE,
                BigDecimal.valueOf(500.0), "mg", null,
                QuantityUnit.TABLET, 50, 0, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        String token = getAuthToken(patient);
        MvcResult result = mockMvc.perform(get("/api/v1/patient/prescriptions/{pId}/items/{itemId}/matches",
                        prescription.getId(), prescriptionItem.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        List<MatchedListingResponse> matches = objectMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});
        assertThat(matches).isEmpty();
    }

    @Test
    @DisplayName("Eligibility rule: wrong quantity unit excluded")
    void testWrongUnitExcluded() throws Exception {
        // Prescribed: TABLETS. Listing: BOTTLES
        createListing(approvedDonor, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(500.0), "mg", null,
                QuantityUnit.BOTTLE, 50, 0, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        String token = getAuthToken(patient);
        MvcResult result = mockMvc.perform(get("/api/v1/patient/prescriptions/{pId}/items/{itemId}/matches",
                        prescription.getId(), prescriptionItem.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        List<MatchedListingResponse> matches = objectMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});
        assertThat(matches).isEmpty();
    }

    @Test
    @DisplayName("Eligibility rule: expired within buffer excluded")
    void testExpiredWithinBufferExcluded() throws Exception {
        // Handover buffer is 14 days; listing expiring in 10 days must be excluded
        createListing(approvedDonor, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(500.0), "mg", null,
                QuantityUnit.TABLET, 50, 0, 0,
                LocalDate.now().plusDays(10), ListingStatus.APPROVED);

        String token = getAuthToken(patient);
        MvcResult result = mockMvc.perform(get("/api/v1/patient/prescriptions/{pId}/items/{itemId}/matches",
                        prescription.getId(), prescriptionItem.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        List<MatchedListingResponse> matches = objectMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});
        assertThat(matches).isEmpty();
    }

    @Test
    @DisplayName("Eligibility rule: fully reserved listing excluded")
    void testFullyReservedExcluded() throws Exception {
        // total 50, reserved 50 -> unreserved 0
        createListing(approvedDonor, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(500.0), "mg", null,
                QuantityUnit.TABLET, 50, 50, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        String token = getAuthToken(patient);
        MvcResult result = mockMvc.perform(get("/api/v1/patient/prescriptions/{pId}/items/{itemId}/matches",
                        prescription.getId(), prescriptionItem.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        List<MatchedListingResponse> matches = objectMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});
        assertThat(matches).isEmpty();
    }

    @Test
    @DisplayName("Eligibility rule: blocked donor excluded")
    void testBlockedDonorExcluded() throws Exception {
        User blockedDonor = createUniqueUser("BlockedDonor", UserRole.DONOR, DonorType.INDIVIDUAL, "Colombo",
                null, null, true, VerificationStatus.APPROVED);

        createListing(blockedDonor, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(500.0), "MG", null,
                QuantityUnit.TABLET, 50, 0, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        String token = getAuthToken(patient);
        MvcResult result = mockMvc.perform(get("/api/v1/patient/prescriptions/{pId}/items/{itemId}/matches",
                        prescription.getId(), prescriptionItem.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        List<MatchedListingResponse> matches = objectMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});
        assertThat(matches).isEmpty();
    }

    @Test
    @DisplayName("Eligibility rule: unapproved donor excluded")
    void testUnapprovedDonorExcluded() throws Exception {
        User pendingDonor = createUniqueUser("PendingDonor", UserRole.DONOR, DonorType.INDIVIDUAL, "Colombo",
                null, null, false, VerificationStatus.PENDING);

        createListing(pendingDonor, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(500.0), "MG", null,
                QuantityUnit.TABLET, 50, 0, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        String token = getAuthToken(patient);
        MvcResult result = mockMvc.perform(get("/api/v1/patient/prescriptions/{pId}/items/{itemId}/matches",
                        prescription.getId(), prescriptionItem.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        List<MatchedListingResponse> matches = objectMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});
        assertThat(matches).isEmpty();
    }

    @Test
    @DisplayName("Eligibility rule: own listing excluded (self-matching prevented)")
    void testOwnListingExcluded() throws Exception {
        // Patient's own listing
        createListing(patient, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(500.0), "mg", null,
                QuantityUnit.TABLET, 50, 0, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        String token = getAuthToken(patient);
        MvcResult result = mockMvc.perform(get("/api/v1/patient/prescriptions/{pId}/items/{itemId}/matches",
                        prescription.getId(), prescriptionItem.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        List<MatchedListingResponse> matches = objectMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});
        assertThat(matches).isEmpty();
    }

    @Test
    @DisplayName("Eligibility rule: combination label vs value matching")
    void testCombinationLabelVsValueExcluded() throws Exception {
        PrescriptionItem comboItem = prescriptionItemRepository.save(PrescriptionItem.builder()
                .prescription(prescription)
                .catalogId(combinationCatalog.getId())
                .dosageForm(DosageForm.TABLET)
                .strengthLabel("500mg/125mg")
                .quantity(30)
                .quantityUnit(QuantityUnit.TABLET)
                .build());

        // Listing with mismatched strength label
        createListing(approvedDonor, combinationCatalog, DosageForm.TABLET,
                null, null, "250mg/62.5mg",
                QuantityUnit.TABLET, 30, 0, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        // Listing with matched strength label
        Listing matchedComboListing = createListing(approvedDonor, combinationCatalog, DosageForm.TABLET,
                null, null, "500mg/125mg",
                QuantityUnit.TABLET, 30, 0, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        String token = getAuthToken(patient);
        MvcResult result = mockMvc.perform(get("/api/v1/patient/prescriptions/{pId}/items/{itemId}/matches",
                        prescription.getId(), comboItem.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        List<MatchedListingResponse> matches = objectMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});
        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).getListingId()).isEqualTo(matchedComboListing.getId());
    }

    @Test
    @DisplayName("Ranking order: coverage, distance, expiry, tiebreak")
    void testRankingOrderCoverageDistanceExpiryTiebreak() throws Exception {
        // Patient need: 100
        // Donor 1 (Kandy, ~94 km): total 120 (covers=true), expiry in 6 months
        Listing l1 = createListing(approvedDonor, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(500.0), "mg", null,
                QuantityUnit.TABLET, 120, 0, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        // Donor 2 (Galle: 6.0535, 80.2210, ~108 km): total 150 (covers=true), expiry in 3 months (earlier expiry)
        User donorGalle = createUniqueUser("GalleDonor", UserRole.DONOR, DonorType.INDIVIDUAL, "Galle",
                BigDecimal.valueOf(6.0535), BigDecimal.valueOf(80.2210), false, VerificationStatus.APPROVED);

        Listing l2 = createListing(donorGalle, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(500.0), "MG", null,
                QuantityUnit.TABLET, 150, 0, 0,
                LocalDate.now().plusMonths(3), ListingStatus.APPROVED);

        // Donor 3 (Colombo closer: 6.9100, 79.8500, ~2 km): total 40 (covers=false, partial)
        User donorColombo = createUniqueUser("CmbDonor", UserRole.DONOR, DonorType.INDIVIDUAL, "Colombo",
                BigDecimal.valueOf(6.9100), BigDecimal.valueOf(79.8500), false, VerificationStatus.APPROVED);

        Listing l3 = createListing(donorColombo, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(500.0), "MG", null,
                QuantityUnit.TABLET, 40, 0, 0,
                LocalDate.now().plusMonths(1), ListingStatus.APPROVED);

        String token = getAuthToken(patient);
        MvcResult result = mockMvc.perform(get("/api/v1/patient/prescriptions/{pId}/items/{itemId}/matches",
                        prescription.getId(), prescriptionItem.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        List<MatchedListingResponse> matches = objectMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});

        assertThat(matches).hasSize(3);
        // l1 and l2 cover need (100). l1 is closer (Kandy ~94 km vs Galle ~108 km)
        assertThat(matches.get(0).getListingId()).isEqualTo(l1.getId());
        assertThat(matches.get(0).isCoversPrescribedQuantity()).isTrue();

        assertThat(matches.get(1).getListingId()).isEqualTo(l2.getId());
        assertThat(matches.get(1).isCoversPrescribedQuantity()).isTrue();

        // l3 does not cover need, so ranked last despite being closest
        assertThat(matches.get(2).getListingId()).isEqualTo(l3.getId());
        assertThat(matches.get(2).isCoversPrescribedQuantity()).isFalse();
    }

    @Test
    @DisplayName("Ranking: missing coordinates ranked last")
    void testMissingCoordinatesRankedLast() throws Exception {
        User donorNoCoords = createUniqueUser("NoCoordsDonor", UserRole.DONOR, DonorType.INDIVIDUAL, "Unknown",
                null, null, false, VerificationStatus.APPROVED);

        Listing lCoords = createListing(approvedDonor, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(500.0), "MG", null,
                QuantityUnit.TABLET, 100, 0, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        Listing lNoCoords = createListing(donorNoCoords, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(500.0), "MG", null,
                QuantityUnit.TABLET, 100, 0, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        String token = getAuthToken(patient);
        MvcResult result = mockMvc.perform(get("/api/v1/patient/prescriptions/{pId}/items/{itemId}/matches",
                        prescription.getId(), prescriptionItem.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        List<MatchedListingResponse> matches = objectMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});

        assertThat(matches).hasSize(2);
        assertThat(matches.get(0).getListingId()).isEqualTo(lCoords.getId());
        assertThat(matches.get(0).getDistanceKm()).isNotNull();

        assertThat(matches.get(1).getListingId()).isEqualTo(lNoCoords.getId());
        assertThat(matches.get(1).getDistanceKm()).isNull();
    }

    @Test
    @DisplayName("Remaining-need math with partial claims")
    void testRemainingNeedMathWithPartialClaims() throws Exception {
        // Prescription item quantity = 100
        // Create an existing claim in REQUESTED for 60
        Listing otherListing = createListing(approvedDonor, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(500.0), "MG", null,
                QuantityUnit.TABLET, 200, 0, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        claimRepository.save(Claim.builder()
                .prescriptionItem(prescriptionItem)
                .listing(otherListing)
                .patient(patient)
                .quantityRequested(60)
                .status(ClaimStatus.REQUESTED)
                .build());

        // Remaining needed quantity is now 100 - 60 = 40
        // A listing of 50 should cover remaining need (50 >= 40)
        Listing candidate50 = createListing(approvedDonor, standardCatalog, DosageForm.TABLET,
                BigDecimal.valueOf(500.0), "MG", null,
                QuantityUnit.TABLET, 50, 0, 0,
                LocalDate.now().plusMonths(6), ListingStatus.APPROVED);

        String token = getAuthToken(patient);
        MvcResult result = mockMvc.perform(get("/api/v1/patient/prescriptions/{pId}/items/{itemId}/matches",
                        prescription.getId(), prescriptionItem.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        List<MatchedListingResponse> matches = objectMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});

        MatchedListingResponse match50 = matches.stream()
                .filter(m -> m.getListingId().equals(candidate50.getId()))
                .findFirst()
                .orElseThrow();

        assertThat(match50.isCoversPrescribedQuantity()).isTrue();
    }

    @Test
    @DisplayName("5,000-listing seed performance: matches and search return in < 2 seconds")
    void test5000ListingSeedPerformanceReturnsUnderTwoSeconds() throws Exception {
        // Batch insert 5000 listings using JdbcTemplate
        StringBuilder sql = new StringBuilder("""
            INSERT INTO listings (
                id, donor_id, catalog_id, dosage_form, strength_value, strength_unit,
                quantity_total, quantity_reserved, quantity_handed_over, quantity_unit,
                batch_number, expiry_date, status, packaging_sealed, listing_type, created_at, updated_at
            ) VALUES
        """);

        LocalDate futureExpiry = LocalDate.now().plusMonths(12);
        UUID donorId = approvedDonor.getId();
        UUID catId = standardCatalog.getId();
        UUID otherCatId = catalogRepository.findByCode("CVD-12").orElseThrow().getId();

        for (int i = 0; i < 5000; i++) {
            UUID id = UUID.randomUUID();
            UUID currentCatId = (i < 50) ? catId : otherCatId;
            sql.append(String.format(
                    "('%s', '%s', '%s', 'TABLET', 500.0, 'MG', 100, 0, 0, 'TABLET', 'B-%d', '%s', 'APPROVED', true, 'DONATE', NOW(), NOW())",
                    id, donorId, currentCatId, i, futureExpiry
            ));
            if (i < 4999) {
                sql.append(",");
            }
        }
        jdbcTemplate.execute(sql.toString());

        String token = getAuthToken(patient);

        // 1. Matches endpoint timing
        long startMatches = System.currentTimeMillis();
        MvcResult matchResult = mockMvc.perform(get("/api/v1/patient/prescriptions/{pId}/items/{itemId}/matches",
                        prescription.getId(), prescriptionItem.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        long elapsedMatches = System.currentTimeMillis() - startMatches;

        assertThat(elapsedMatches)
                .as("Matching on 5,000 listings should execute in under 2 seconds")
                .isLessThan(2000);

        // 2. Search endpoint timing
        long startSearch = System.currentTimeMillis();
        MvcResult searchResult = mockMvc.perform(get("/api/v1/listings/search")
                        .param("q", standardCatalog.getGenericName())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        long elapsedSearch = System.currentTimeMillis() - startSearch;

        assertThat(elapsedSearch)
                .as("Public search on 5,000 listings should execute in under 2 seconds")
                .isLessThan(2000);
    }
}
