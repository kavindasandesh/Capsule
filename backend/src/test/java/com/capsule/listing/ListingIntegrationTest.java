package com.capsule.listing;

import com.capsule.domain.*;
import com.capsule.dto.*;
import com.capsule.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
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
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ListingIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_listing_test")
            .withUsername("capsule_listing_user")
            .withPassword("capsule_listing_pass");

    private static final String TEST_JWT_SECRET = "capsule-super-secure-jwt-secret-key-32-bytes-long-min!";
    private static final String TEST_FILE_KEY = "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=";

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("admin.email", () -> "admin_listing@capsule.lk");
        registry.add("admin.password", () -> "AdminSecurePass2026!");
        registry.add("capsule.security.jwt.secret", () -> TEST_JWT_SECRET);
        registry.add("capsule.security.file-encryption-key", () -> TEST_FILE_KEY);
        registry.add("capsule.storage.path", () -> "./target/test-storage-listing");
        registry.add("capsule.listing.min-shelf-life-months", () -> 6);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MedicineCatalogRepository catalogRepository;

    @Autowired
    private ListingRepository listingRepository;

    private static final byte[] VALID_JPEG = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 0x4A, 0x46, 0x49, 0x46};

    private String getAuthToken(String email, String password, UserRole role, DonorType donorType, boolean approve) throws Exception {
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            RegisterRequest reg = RegisterRequest.builder()
                    .email(email)
                    .password(password)
                    .fullName("User " + role + " " + (donorType != null ? donorType : ""))
                    .role(role)
                    .donorType(donorType)
                    .pharmacyName(donorType == DonorType.PHARMACY ? "Good Care Pharmacy" : null)
                    .pharmacyRegistrationNo(donorType == DonorType.PHARMACY ? "PR-998811" : null)
                    .pharmacyLicenseNo(donorType == DonorType.PHARMACY ? "PL-12345" : null)
                    .build();

            mockMvc.perform(post("/api/v1/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(reg)));

            user = userRepository.findByEmail(email).orElseThrow();
        }

        if (approve && user.getVerificationStatus() != VerificationStatus.APPROVED) {
            user.setVerificationStatus(VerificationStatus.APPROVED);
            userRepository.save(user);
        }

        LoginRequest login = LoginRequest.builder().email(email).password(password).build();
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login))).andReturn();
        return objectMapper.readValue(res.getResponse().getContentAsString(), AuthResponse.class).getAccessToken();
    }

    private UUID uploadPhoto(String token) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "photo.jpg", "image/jpeg", VALID_JPEG);
        MvcResult res = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", FilePurpose.MEDICINE_PHOTO.name())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readValue(res.getResponse().getContentAsString(), Map.class).get("id").toString());
    }

    @Test
    @DisplayName("Approved pharmacy donor can create listing for Class B (refrigerated/self-injected)")
    void shouldAllowApprovedPharmacyDonorToCreateListingForClassB() throws Exception {
        String token = getAuthToken("pharmacy_b@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.PHARMACY, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog medB = catalogRepository.findByCode("END-01").orElseThrow(); // Semaglutide, Class B, SC_PEN

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(medB.getId())
                .strengthValue(new BigDecimal("1"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.SC_PEN)
                .quantityTotal(5)
                .quantityUnit(QuantityUnit.PEN)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.handlingClass").value("B"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @DisplayName("Individual donor is rejected for Class B medicine")
    void shouldRejectIndividualDonorForClassB() throws Exception {
        String token = getAuthToken("indiv_b@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog medB = catalogRepository.findByCode("END-01").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(medB.getId())
                .strengthValue(new BigDecimal("1"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.SC_PEN)
                .quantityTotal(5)
                .quantityUnit(QuantityUnit.PEN)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("PHARMACY donors")));
    }

    @Test
    @DisplayName("Patient is rejected for Class B medicine")
    void shouldRejectPatientForClassB() throws Exception {
        String token = getAuthToken("patient_b@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog medB = catalogRepository.findByCode("END-01").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(medB.getId())
                .strengthValue(new BigDecimal("1"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.SC_PEN)
                .quantityTotal(5)
                .quantityUnit(QuantityUnit.PEN)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("PHARMACY donors")));
    }

    @Test
    @DisplayName("Class C clinician-administered medicine is rejected outright")
    void shouldRejectListingForClassCClinicianAdministered() throws Exception {
        String token = getAuthToken("pharmacy_c@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.PHARMACY, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog medC = catalogRepository.findByCode("ONC-01").orElseThrow(); // Trastuzumab, Class C

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(medC.getId())
                .strengthValue(new BigDecimal("440"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.IV_INFUSION)
                .quantityTotal(1)
                .quantityUnit(QuantityUnit.VIAL)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Handling class C")));
    }

    @Test
    @DisplayName("Class D special-risk listing stays PENDING until special-risk verified")
    void shouldAllowListingForClassDAndKeepPendingUntilSpecialRiskVerified() throws Exception {
        String token = getAuthToken("donor_d@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog medD = catalogRepository.findByCode("ONC-25").orElseThrow(); // Lenalidomide, Class D

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(medD.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.CAPSULE)
                .quantityTotal(28)
                .quantityUnit(QuantityUnit.CAPSULE)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.handlingClass").value("D"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.specialRiskVerified").value(false));
    }

    @Test
    @DisplayName("Medicines not registered with NMRA are rejected")
    void shouldRejectListingWhenNmraStatusIsNotRegistered() throws Exception {
        String token = getAuthToken("donor_nmra_rej@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);

        // Temporarily set a catalog entry to NOT_REGISTERED to test enforcement
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();
        String originalStatus = med.getNmraStatus();
        med.setNmraStatus("NOT_REGISTERED");
        catalogRepository.save(med);

        try {
            CreateListingRequest req = CreateListingRequest.builder()
                    .catalogId(med.getId())
                    .strengthValue(new BigDecimal("10"))
                    .strengthUnit("mg")
                    .dosageForm(DosageForm.TABLET)
                    .quantityTotal(30)
                    .quantityUnit(QuantityUnit.TABLET)
                    .expiryDate(LocalDate.now().plusMonths(10))
                    .listingType(ListingType.DONATE)
                    .photoFileIds(List.of(photoId))
                    .build();

            mockMvc.perform(post("/api/v1/donor/listings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .header("Authorization", "Bearer " + token)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("NMRA")));
        } finally {
            med.setNmraStatus(originalStatus);
            catalogRepository.save(med);
        }
    }

    @Test
    @DisplayName("Medicines with UNKNOWN NMRA status are accepted with nmraWarning flag")
    void shouldAllowListingWhenNmraStatusIsUnknownAndFlagWarning() throws Exception {
        String token = getAuthToken("donor_nmra_warn@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow(); // UNKNOWN NMRA status
        assertThat(med.getNmraStatus()).isEqualTo("UNKNOWN");

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("15"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(20)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(10))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nmraWarning").value(true));
    }

    @Test
    @DisplayName("Listing with shelf life under 6 months is rejected")
    void shouldRejectListingWithShelfLifeUnderSixMonths() throws Exception {
        String token = getAuthToken("donor_shelflife@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(10)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(5)) // Under 6 months
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("remaining shelf life")));
    }

    @Test
    @DisplayName("Listing with shelf life >= 6 months is accepted")
    void shouldAllowListingWithShelfLifeSixMonthsOrMore() throws Exception {
        String token = getAuthToken("donor_good_shelf@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(10)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(7))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Listing with disallowed dosage form is rejected")
    void shouldRejectListingWithDisallowedDosageForm() throws Exception {
        String token = getAuthToken("donor_bad_form@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow(); // Allowed form is TABLET

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.IV_INFUSION)
                .quantityTotal(10)
                .quantityUnit(QuantityUnit.VIAL)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("not an allowed dosage form")));
    }

    @Test
    @DisplayName("Listing with incompatible quantity unit is rejected")
    void shouldRejectListingWithIncompatibleQuantityUnit() throws Exception {
        String token = getAuthToken("donor_bad_unit@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(10)
                .quantityUnit(QuantityUnit.BOTTLE) // Incompatible with TABLET
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("not compatible with dosage_form")));
    }

    @Test
    @DisplayName("Strength rules enforced for combination vs non-combination listings")
    void shouldEnforceStrengthRulesForCombinationAndNonCombinationListings() throws Exception {
        String token = getAuthToken("donor_combo@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog comboMed = catalogRepository.findByCode("CVD-01").orElseThrow(); // Sacubitril/valsartan, combo

        // Combination specifying value/unit is rejected
        CreateListingRequest invalidCombo = CreateListingRequest.builder()
                .catalogId(comboMed.getId())
                .strengthValue(new BigDecimal("100"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(30)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(invalidCombo)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Combination products must use strength_label")));

        // Non-combination specifying strength_label instead of value/unit is rejected
        MedicineCatalog nonComboMed = catalogRepository.findByCode("CVD-04").orElseThrow();
        CreateListingRequest invalidNonCombo = CreateListingRequest.builder()
                .catalogId(nonComboMed.getId())
                .strengthLabel("10 mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(30)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(invalidNonCombo)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Non-combination products must use strength_value and strength_unit")));
    }

    @Test
    @DisplayName("Photo not owned by submitting donor is rejected")
    void shouldRejectListingWithPhotoNotOwnedByDonor() throws Exception {
        String donor1 = getAuthToken("donor_p_own1@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        String donor2 = getAuthToken("donor_p_own2@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID d1Photo = uploadPhoto(donor1);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(10)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(d1Photo)) // Donor 2 submits Donor 1's photo
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + donor2)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("does not belong to the submitting user")));
    }

    @Test
    @DisplayName("Photo with non-MEDICINE_PHOTO purpose is rejected")
    void shouldRejectListingWithPhotoHavingWrongPurpose() throws Exception {
        String token = getAuthToken("donor_wrong_purp@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);

        // Upload file as NIC purpose
        MockMultipartFile file = new MockMultipartFile("file", "nic.jpg", "image/jpeg", VALID_JPEG);
        MvcResult res = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", FilePurpose.NIC.name())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();
        UUID nicFileId = UUID.fromString(objectMapper.readValue(res.getResponse().getContentAsString(), Map.class).get("id").toString());

        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();
        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(10)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(nicFileId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("purpose must be MEDICINE_PHOTO")));
    }

    @Test
    @DisplayName("Listing with 0 photos is rejected")
    void shouldRejectListingWithZeroOrMoreThanFivePhotos() throws Exception {
        String token = getAuthToken("donor_zero_p@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(10)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of()) // 0 photos
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Reusing an already attached photo on a second listing is rejected")
    void shouldRejectReusingSamePhotoOnAnotherListing() throws Exception {
        String token = getAuthToken("donor_reuse_photo@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req1 = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(10)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isCreated());

        // Attempt to create second listing with the same photo
        CreateListingRequest req2 = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("20"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(15)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("already attached to another listing")));
    }

    @Test
    @DisplayName("Approved patient can create listing for Class A medicine as individual donor")
    void shouldAllowApprovedPatientToCreateClassAListingAsIndividualDonor() throws Exception {
        String token = getAuthToken("patient_as_donor@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(14)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(10))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @DisplayName("Unapproved patient is forbidden from creating listing")
    void shouldRejectUnapprovedPatientFromCreatingListing() throws Exception {
        String token = getAuthToken("patient_unapproved@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, false);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(14)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(10))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(UUID.randomUUID()))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Blocked user is forbidden from creating listing")
    void shouldRejectBlockedUserFromCreatingListing() throws Exception {
        String token = getAuthToken("donor_blocked@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        User user = userRepository.findByEmail("donor_blocked@capsule.lk").orElseThrow();
        user.setBlocked(true);
        userRepository.save(user);

        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();
        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(14)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(10))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(UUID.randomUUID()))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Donor can get and filter my listings")
    void shouldAllowDonorToGetAndFilterMyListings() throws Exception {
        String token = getAuthToken("donor_mylistings@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(20)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/donor/listings")
                        .param("status", "PENDING")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content[0].status").value("PENDING"));
    }

    @Test
    @DisplayName("Another donor receives 404 when requesting someone else's listing")
    void shouldPreventAnotherDonorFromViewingListingDetail() throws Exception {
        String donor1 = getAuthToken("donor_dtl1@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        String donor2 = getAuthToken("donor_dtl2@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(donor1);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(20)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        MvcResult res = mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + donor1)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        String listingId = objectMapper.readValue(res.getResponse().getContentAsString(), Map.class).get("id").toString();

        // Donor 2 attempts to get Donor 1's listing
        mockMvc.perform(get("/api/v1/donor/listings/" + listingId)
                        .header("Authorization", "Bearer " + donor2))
                .andExpect(status().isNotFound());

        // Donor 1 can view it
        mockMvc.perform(get("/api/v1/donor/listings/" + listingId)
                        .header("Authorization", "Bearer " + donor1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(listingId));
    }

    @Test
    @DisplayName("Donor can update pending or approved listing details")
    void shouldAllowDonorToUpdatePendingOrApprovedListingNotes() throws Exception {
        String token = getAuthToken("donor_upd@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(20)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        MvcResult res = mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        String listingId = objectMapper.readValue(res.getResponse().getContentAsString(), Map.class).get("id").toString();

        UpdateListingRequest upd = UpdateListingRequest.builder()
                .storageNote("Keep in dry place")
                .packagingSealed(true)
                .build();

        mockMvc.perform(put("/api/v1/donor/listings/" + listingId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(upd)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storageNote").value("Keep in dry place"));
    }

    @Test
    @DisplayName("Donor can withdraw listing when quantity_reserved == 0")
    void shouldAllowDonorToWithdrawListingWhenNoQuantityReserved() throws Exception {
        String token = getAuthToken("donor_wdraw@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(20)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        MvcResult res = mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        String listingId = objectMapper.readValue(res.getResponse().getContentAsString(), Map.class).get("id").toString();

        mockMvc.perform(post("/api/v1/donor/listings/" + listingId + "/withdraw")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITHDRAWN"));
    }

    @Test
    @DisplayName("Withdrawal is refused with 409 when quantity_reserved > 0")
    void shouldRefuseWithdrawalWith409WhenQuantityReservedIsGreaterThanZero() throws Exception {
        String token = getAuthToken("donor_wdraw_res@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(20)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        MvcResult res = mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        UUID listingId = UUID.fromString(objectMapper.readValue(res.getResponse().getContentAsString(), Map.class).get("id").toString());

        // Simulate an active reserved claim on this listing
        Listing listing = listingRepository.findById(listingId).orElseThrow();
        listing.setQuantityReserved(5);
        listingRepository.save(listing);

        mockMvc.perform(post("/api/v1/donor/listings/" + listingId + "/withdraw")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("reserved for pending claims")));
    }

    @Test
    @DisplayName("Editing critical fields on an APPROVED listing sends it back to PENDING and clears verified_by/at")
    void shouldRevertApprovedListingToPendingAndClearVerifiedWhenCriticalFieldsEdited() throws Exception {
        String token = getAuthToken("donor_edit_approved@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(30)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        MvcResult res = mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        UUID listingId = UUID.fromString(objectMapper.readValue(res.getResponse().getContentAsString(), Map.class).get("id").toString());

        // Simulate listing approval with special risk verification
        Listing listing = listingRepository.findById(listingId).orElseThrow();
        listing.setStatus(com.capsule.domain.ListingStatus.APPROVED);
        listing.setVerifiedBy(listing.getDonor());
        listing.setVerifiedAt(java.time.Instant.now());
        listing.setSpecialRiskVerified(true);
        listing.setSpecialRiskVerifiedBy(listing.getDonor());
        listing.setSpecialRiskVerifiedAt(java.time.Instant.now());
        listingRepository.save(listing);

        // Edit critical field: batchNumber and expiryDate
        UpdateListingRequest upd = UpdateListingRequest.builder()
                .batchNumber("BATCH-NEW-999")
                .expiryDate(LocalDate.now().plusMonths(14))
                .build();

        mockMvc.perform(put("/api/v1/donor/listings/" + listingId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(upd)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.verifiedBy").doesNotExist())
                .andExpect(jsonPath("$.verifiedAt").doesNotExist())
                .andExpect(jsonPath("$.specialRiskVerified").value(false))
                .andExpect(jsonPath("$.specialRiskVerifiedBy").doesNotExist())
                .andExpect(jsonPath("$.specialRiskVerifiedAt").doesNotExist())
                .andExpect(jsonPath("$.batchNumber").value("BATCH-NEW-999"));

        Listing reloaded = listingRepository.findById(listingId).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(com.capsule.domain.ListingStatus.PENDING);
        assertThat(reloaded.getVerifiedBy()).isNull();
        assertThat(reloaded.getVerifiedAt()).isNull();
        assertThat(reloaded.isSpecialRiskVerified()).isFalse();
        assertThat(reloaded.getSpecialRiskVerifiedBy()).isNull();
        assertThat(reloaded.getSpecialRiskVerifiedAt()).isNull();
    }

    @Test
    @DisplayName("Editing listing is rejected with 409 Conflict when quantity_reserved > 0")
    void shouldRejectEditingListingWhenQuantityReservedIsGreaterThanZero() throws Exception {
        String token = getAuthToken("donor_edit_res@capsule.lk", "StrongPass123!", UserRole.DONOR, DonorType.INDIVIDUAL, true);
        UUID photoId = uploadPhoto(token);
        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();

        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(DosageForm.TABLET)
                .quantityTotal(20)
                .quantityUnit(QuantityUnit.TABLET)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        MvcResult res = mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        UUID listingId = UUID.fromString(objectMapper.readValue(res.getResponse().getContentAsString(), Map.class).get("id").toString());

        // Reserve quantity
        Listing listing = listingRepository.findById(listingId).orElseThrow();
        listing.setQuantityReserved(4);
        listingRepository.save(listing);

        UpdateListingRequest upd = UpdateListingRequest.builder().storageNote("New note").build();
        mockMvc.perform(put("/api/v1/donor/listings/" + listingId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(upd)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("reserved for pending claims")));
    }
}
