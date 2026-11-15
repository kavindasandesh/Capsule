package com.capsule.listing;

import com.capsule.domain.*;
import com.capsule.dto.MatchedListingResponse;
import com.capsule.dto.PageResponse;
import com.capsule.repository.ListingRepository;
import com.capsule.repository.MedicineCatalogRepository;
import com.capsule.repository.UserRepository;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class PublicListingSearchIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_listing_search_test")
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
        registry.add("capsule.storage.path", () -> "./target/test-storage-listing-search");
        registry.add("capsule.listing.handover-buffer-days", () -> 14);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ListingRepository listingRepository;

    @Autowired
    private MedicineCatalogRepository catalogRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User approvedPatient;
    private User pendingPatient;
    private User blockedPatient;
    private User approvedDonor;
    private User pendingDonor;
    private User blockedDonor;
    private MedicineCatalog catalogCvd;
    private MedicineCatalog catalogRar;

    private User createUniqueUser(String prefix, UserRole role, DonorType donorType, VerificationStatus status, boolean blocked) {
        String rand = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return userRepository.save(User.builder()
                .email(prefix.toLowerCase() + "_" + rand + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .fullName(prefix + " FullName " + rand)
                .phone("077" + rand.substring(0, 7))
                .nicNumber("19" + rand + "00")
                .role(role)
                .donorType(donorType)
                .pharmacyName(donorType == DonorType.PHARMACY ? "City Pharmacy " + rand : null)
                .verificationStatus(status)
                .isBlocked(blocked)
                .district("Colombo")
                .publicAlias((role == UserRole.PATIENT ? "PT-" : "DN-") + rand.toUpperCase())
                .build());
    }

    @BeforeEach
    void setUp() {
        listingRepository.deleteAll();

        approvedPatient = createUniqueUser("ApprPatient", UserRole.PATIENT, null, VerificationStatus.APPROVED, false);
        pendingPatient = createUniqueUser("PendPatient", UserRole.PATIENT, null, VerificationStatus.PENDING, false);
        blockedPatient = createUniqueUser("BlkPatient", UserRole.PATIENT, null, VerificationStatus.APPROVED, true);

        approvedDonor = createUniqueUser("ApprDonor", UserRole.DONOR, DonorType.PHARMACY, VerificationStatus.APPROVED, false);
        pendingDonor = createUniqueUser("PendDonor", UserRole.DONOR, DonorType.INDIVIDUAL, VerificationStatus.PENDING, false);
        blockedDonor = createUniqueUser("BlkDonor", UserRole.DONOR, DonorType.INDIVIDUAL, VerificationStatus.APPROVED, true);

        catalogCvd = catalogRepository.findByCode("CVD-02").orElseThrow();
        catalogRar = catalogRepository.findByCode("RAR-01").orElseThrow();
    }

    private Listing createListing(User donor, MedicineCatalog catalog, ListingStatus status, int total, int reserved, int handedOver, LocalDate expiry) {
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
                .expiryDate(expiry)
                .status(status)
                .listingType(ListingType.DONATE)
                .batchNumber("B-" + UUID.randomUUID().toString().substring(0, 5))
                .packagingSealed(true)
                .build());
    }

    @Test
    @DisplayName("Filter by query q: matches display name, generic name, or example brand case-insensitively")
    void testSearchByQueryFilter() throws Exception {
        createListing(approvedDonor, catalogCvd, ListingStatus.APPROVED, 50, 0, 0, LocalDate.now().plusMonths(6));
        createListing(approvedDonor, catalogRar, ListingStatus.APPROVED, 50, 0, 0, LocalDate.now().plusMonths(6));

        String token = jwtService.generateAccessToken(approvedPatient);

        // Search for CVD display name prefix "Dapagliflozin" or code/brand
        String q = catalogCvd.getDisplayName().substring(0, 5).toLowerCase();
        MvcResult result = mockMvc.perform(get("/api/v1/listings/search")
                        .header("Authorization", "Bearer " + token)
                        .param("q", q))
                .andExpect(status().isOk())
                .andReturn();

        PageResponse<MatchedListingResponse> page = objectMapper.readValue(
                result.getResponse().getContentAsString(),
                new TypeReference<>() {});

        assertThat(page.getContent()).isNotEmpty();
        assertThat(page.getContent()).allMatch(l -> l.getCatalogCode().equals(catalogCvd.getCode()));
    }

    @Test
    @DisplayName("Filter by catalogId: returns only listings for that catalog ID")
    void testSearchByCatalogIdFilter() throws Exception {
        createListing(approvedDonor, catalogCvd, ListingStatus.APPROVED, 50, 0, 0, LocalDate.now().plusMonths(6));
        createListing(approvedDonor, catalogRar, ListingStatus.APPROVED, 50, 0, 0, LocalDate.now().plusMonths(6));

        String token = jwtService.generateAccessToken(approvedPatient);

        MvcResult result = mockMvc.perform(get("/api/v1/listings/search")
                        .header("Authorization", "Bearer " + token)
                        .param("catalogId", catalogRar.getId().toString()))
                .andExpect(status().isOk())
                .andReturn();

        PageResponse<MatchedListingResponse> page = objectMapper.readValue(
                result.getResponse().getContentAsString(),
                new TypeReference<>() {});

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).getCatalogId()).isEqualTo(catalogRar.getId());
    }

    @Test
    @DisplayName("Filter by category: matches category case-insensitively")
    void testSearchByCategoryFilter() throws Exception {
        createListing(approvedDonor, catalogCvd, ListingStatus.APPROVED, 50, 0, 0, LocalDate.now().plusMonths(6));
        createListing(approvedDonor, catalogRar, ListingStatus.APPROVED, 50, 0, 0, LocalDate.now().plusMonths(6));

        String token = jwtService.generateAccessToken(approvedPatient);

        MvcResult result = mockMvc.perform(get("/api/v1/listings/search")
                        .header("Authorization", "Bearer " + token)
                        .param("category", catalogCvd.getCategory().toLowerCase()))
                .andExpect(status().isOk())
                .andReturn();

        PageResponse<MatchedListingResponse> page = objectMapper.readValue(
                result.getResponse().getContentAsString(),
                new TypeReference<>() {});

        assertThat(page.getContent()).isNotEmpty();
        assertThat(page.getContent()).allMatch(l -> l.getCatalogCode().equals(catalogCvd.getCode()));
    }

    @Test
    @DisplayName("Filter by dosageForm: matches dosage form")
    void testSearchByDosageFormFilter() throws Exception {
        createListing(approvedDonor, catalogCvd, ListingStatus.APPROVED, 50, 0, 0, LocalDate.now().plusMonths(6));

        String token = jwtService.generateAccessToken(approvedPatient);

        MvcResult matchResult = mockMvc.perform(get("/api/v1/listings/search")
                        .header("Authorization", "Bearer " + token)
                        .param("dosageForm", "TABLET"))
                .andExpect(status().isOk())
                .andReturn();

        PageResponse<MatchedListingResponse> page = objectMapper.readValue(
                matchResult.getResponse().getContentAsString(),
                new TypeReference<>() {});
        assertThat(page.getContent()).hasSize(1);

        MvcResult noMatchResult = mockMvc.perform(get("/api/v1/listings/search")
                        .header("Authorization", "Bearer " + token)
                        .param("dosageForm", "CAPSULE"))
                .andExpect(status().isOk())
                .andReturn();

        PageResponse<MatchedListingResponse> emptyPage = objectMapper.readValue(
                noMatchResult.getResponse().getContentAsString(),
                new TypeReference<>() {});
        assertThat(emptyPage.getContent()).isEmpty();
    }

    @Test
    @DisplayName("Eligibility exclusions: unapproved listing, unapproved donor, blocked donor, buffer expiry, and zero unreserved are excluded")
    void testSearchEligibilityExclusions() throws Exception {
        // 1. Valid eligible listing
        Listing valid = createListing(approvedDonor, catalogCvd, ListingStatus.APPROVED, 100, 0, 0, LocalDate.now().plusMonths(6));

        // 2. Unapproved status
        createListing(approvedDonor, catalogCvd, ListingStatus.PENDING, 100, 0, 0, LocalDate.now().plusMonths(6));

        // 3. Unapproved donor
        createListing(pendingDonor, catalogCvd, ListingStatus.APPROVED, 100, 0, 0, LocalDate.now().plusMonths(6));

        // 4. Blocked donor
        createListing(blockedDonor, catalogCvd, ListingStatus.APPROVED, 100, 0, 0, LocalDate.now().plusMonths(6));

        // 5. Expiry within 14-day buffer (today + 10 days)
        createListing(approvedDonor, catalogCvd, ListingStatus.APPROVED, 100, 0, 0, LocalDate.now().plusDays(10));

        // 6. Zero unreserved quantity (total 100, reserved 100)
        createListing(approvedDonor, catalogCvd, ListingStatus.APPROVED, 100, 100, 0, LocalDate.now().plusMonths(6));

        String token = jwtService.generateAccessToken(approvedPatient);

        MvcResult result = mockMvc.perform(get("/api/v1/listings/search")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        PageResponse<MatchedListingResponse> page = objectMapper.readValue(
                result.getResponse().getContentAsString(),
                new TypeReference<>() {});

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).getListingId()).isEqualTo(valid.getId());
    }

    @Test
    @DisplayName("Pagination: respects page and size parameters")
    void testSearchPagination() throws Exception {
        for (int i = 0; i < 5; i++) {
            createListing(approvedDonor, catalogCvd, ListingStatus.APPROVED, 10 + i, 0, 0, LocalDate.now().plusMonths(6));
        }

        String token = jwtService.generateAccessToken(approvedPatient);

        MvcResult result = mockMvc.perform(get("/api/v1/listings/search")
                        .header("Authorization", "Bearer " + token)
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andReturn();

        PageResponse<MatchedListingResponse> page = objectMapper.readValue(
                result.getResponse().getContentAsString(),
                new TypeReference<>() {});

        assertThat(page.getContent()).hasSize(2);
        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(page.getTotalPages()).isEqualTo(3);
        assertThat(page.getPageNumber()).isEqualTo(0);
        assertThat(page.getPageSize()).isEqualTo(2);
    }

    @Test
    @DisplayName("Unapproved and blocked users are rejected with 401 or 403")
    void testUnapprovedAndBlockedUsersRejected() throws Exception {
        // Unauthenticated -> 401
        mockMvc.perform(get("/api/v1/listings/search"))
                .andExpect(status().isUnauthorized());

        // Pending patient -> 403
        String pendingPatientToken = jwtService.generateAccessToken(pendingPatient);
        mockMvc.perform(get("/api/v1/listings/search")
                        .header("Authorization", "Bearer " + pendingPatientToken))
                .andExpect(status().isForbidden());

        // Pending donor -> 403
        String pendingDonorToken = jwtService.generateAccessToken(pendingDonor);
        mockMvc.perform(get("/api/v1/listings/search")
                        .header("Authorization", "Bearer " + pendingDonorToken))
                .andExpect(status().isForbidden());

        // Blocked user token is rejected by auth filter -> 401
        String blockedToken = jwtService.generateAccessToken(blockedPatient);
        mockMvc.perform(get("/api/v1/listings/search")
                        .header("Authorization", "Bearer " + blockedToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Minimal donor DTO: exposes donorType, district, pharmacyName but strictly NO contact PII")
    void testSearchMinimalDonorDtoExposesNoContactPii() throws Exception {
        createListing(approvedDonor, catalogCvd, ListingStatus.APPROVED, 100, 0, 0, LocalDate.now().plusMonths(6));

        String token = jwtService.generateAccessToken(approvedPatient);

        MvcResult result = mockMvc.perform(get("/api/v1/listings/search")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        String json = result.getResponse().getContentAsString();

        // Safe attributes present
        assertThat(json).contains("\"donorType\":\"PHARMACY\"");
        assertThat(json).contains("\"donorDistrict\":\"Colombo\"");
        assertThat(json).contains("\"pharmacyName\":");

        // PII attributes strictly absent
        assertThat(json).doesNotContain(approvedDonor.getFullName());
        assertThat(json).doesNotContain(approvedDonor.getEmail());
        assertThat(json).doesNotContain(approvedDonor.getPhone());
        assertThat(json).doesNotContain(approvedDonor.getNicNumber());
    }
}
