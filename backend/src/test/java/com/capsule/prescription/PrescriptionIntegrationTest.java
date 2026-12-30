package com.capsule.prescription;

import com.capsule.domain.*;
import com.capsule.dto.*;
import com.capsule.repository.MedicineCatalogRepository;
import com.capsule.repository.UserRepository;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class PrescriptionIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_presc_test")
            .withUsername("capsule_presc_user")
            .withPassword("capsule_presc_pass");

    private static final String TEST_JWT_SECRET = "capsule-super-secure-jwt-secret-key-32-bytes-long-min!";
    private static final String TEST_FILE_KEY = "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=";

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("admin.email", () -> "system_admin@capsule.lk");
        registry.add("admin.password", () -> "AdminSecurePass2026!");
        registry.add("capsule.security.jwt.secret", () -> TEST_JWT_SECRET);
        registry.add("capsule.security.file-encryption-key", () -> TEST_FILE_KEY);
        registry.add("capsule.storage.path", () -> "./target/test-storage-presc");
        registry.add("capsule.prescription.validity-days", () -> 180);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MedicineCatalogRepository catalogRepository;

    private static final byte[] VALID_PDF = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF".getBytes();

    private String getAuthToken(String email, String password, UserRole role) throws Exception {
        if (!userRepository.existsByEmail(email)) {
            RegisterRequest reg = RegisterRequest.builder()
                    .email(email)
                    .password(password)
                    .fullName("User " + role)
                    .role(role)
                    .donorType(role == UserRole.DONOR ? DonorType.INDIVIDUAL : null)
                    .build();
            mockMvc.perform(post("/api/v1/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(reg)));
            User u = userRepository.findByEmail(email).orElseThrow();
            u.setVerificationStatus(VerificationStatus.APPROVED);
            userRepository.save(u);
        }
        LoginRequest login = LoginRequest.builder().email(email).password(password).build();
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login))).andReturn();
        return objectMapper.readValue(res.getResponse().getContentAsString(), AuthResponse.class).getAccessToken();
    }

    private UUID uploadFile(String token, FilePurpose purpose) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "rx.pdf", "application/pdf", VALID_PDF);
        MvcResult res = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", purpose.name())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readValue(res.getResponse().getContentAsString(), Map.class).get("id").toString());
    }

    @Test
    @DisplayName("Create prescription succeeds with default valid_until = issued_date + 180 days")
    void shouldCreatePrescriptionSuccessfully() throws Exception {
        String token = getAuthToken("p_rx_success@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        UUID fileId = uploadFile(token, FilePurpose.PRESCRIPTION);

        // CVD-02 Dapagliflozin (Oral tablet -> TABLET)
        MedicineCatalog med = catalogRepository.findByCode("CVD-02").orElseThrow();

        CreatePrescriptionRequest request = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now().minusDays(5))
                .urgent(false)
                .fileIds(List.of(fileId))
                .items(List.of(PrescriptionItemRequest.builder()
                        .catalogId(med.getId())
                        .strengthValue(new BigDecimal("10"))
                        .strengthUnit("mg")
                        .dosageForm(DosageForm.TABLET)
                        .quantity(30)
                        .quantityUnit(QuantityUnit.TABLET)
                        .build()))
                .build();

        MvcResult result = mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.validUntil").value(LocalDate.now().minusDays(5).plusDays(180).toString()))
                .andExpect(jsonPath("$.items[0].quantity").value(30))
                .andReturn();

        PrescriptionResponse resp = objectMapper.readValue(result.getResponse().getContentAsString(), PrescriptionResponse.class);
        assertThat(resp.getValidUntil()).isEqualTo(resp.getIssuedDate().plusDays(180));
    }

    @Test
    @DisplayName("Future issued_date is rejected")
    void shouldRejectFutureIssuedDate() throws Exception {
        String token = getAuthToken("p_rx_future@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        UUID fileId = uploadFile(token, FilePurpose.PRESCRIPTION);
        MedicineCatalog med = catalogRepository.findByCode("CVD-02").orElseThrow();

        CreatePrescriptionRequest request = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now().plusDays(2)) // in future
                .fileIds(List.of(fileId))
                .items(List.of(PrescriptionItemRequest.builder()
                        .catalogId(med.getId())
                        .strengthValue(new BigDecimal("10"))
                        .strengthUnit("mg")
                        .dosageForm(DosageForm.TABLET)
                        .quantity(30)
                        .quantityUnit(QuantityUnit.TABLET)
                        .build()))
                .build();

        mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("future")));
    }

    @Test
    @DisplayName("Prescription past valid_until is rejected as expired")
    void shouldRejectExpiredPrescription() throws Exception {
        String token = getAuthToken("p_rx_expired@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        UUID fileId = uploadFile(token, FilePurpose.PRESCRIPTION);
        MedicineCatalog med = catalogRepository.findByCode("CVD-02").orElseThrow();

        CreatePrescriptionRequest request = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now().minusDays(200)) // 200 days old (> 180 days)
                .fileIds(List.of(fileId))
                .items(List.of(PrescriptionItemRequest.builder()
                        .catalogId(med.getId())
                        .strengthValue(new BigDecimal("10"))
                        .strengthUnit("mg")
                        .dosageForm(DosageForm.TABLET)
                        .quantity(30)
                        .quantityUnit(QuantityUnit.TABLET)
                        .build()))
                .build();

        mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("already expired")));
    }

    @Test
    @DisplayName("Disallowed dosage form for catalog entry is rejected")
    void shouldRejectDisallowedDosageForm() throws Exception {
        String token = getAuthToken("p_rx_bad_form@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        UUID fileId = uploadFile(token, FilePurpose.PRESCRIPTION);

        // CVD-02 is Oral tablet (TABLET). Specifying IV_INFUSION must be rejected.
        MedicineCatalog med = catalogRepository.findByCode("CVD-02").orElseThrow();

        CreatePrescriptionRequest request = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now())
                .fileIds(List.of(fileId))
                .items(List.of(PrescriptionItemRequest.builder()
                        .catalogId(med.getId())
                        .strengthValue(new BigDecimal("10"))
                        .strengthUnit("mg")
                        .dosageForm(DosageForm.IV_INFUSION)
                        .quantity(10)
                        .quantityUnit(QuantityUnit.VIAL)
                        .build()))
                .build();

        mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("not an allowed dosage form")));
    }

    @Test
    @DisplayName("Incompatible quantity_unit for dosage_form is rejected")
    void shouldRejectIncompatibleQuantityUnit() throws Exception {
        String token = getAuthToken("p_rx_bad_unit@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        UUID fileId = uploadFile(token, FilePurpose.PRESCRIPTION);
        MedicineCatalog med = catalogRepository.findByCode("CVD-02").orElseThrow();

        // Dosage form TABLET paired with BOTTLE quantity unit must be rejected
        CreatePrescriptionRequest request = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now())
                .fileIds(List.of(fileId))
                .items(List.of(PrescriptionItemRequest.builder()
                        .catalogId(med.getId())
                        .strengthValue(new BigDecimal("10"))
                        .strengthUnit("mg")
                        .dosageForm(DosageForm.TABLET)
                        .quantity(5)
                        .quantityUnit(QuantityUnit.BOTTLE)
                        .build()))
                .build();

        mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("not compatible with dosage_form")));
    }

    @Test
    @DisplayName("Someone else's file ID or wrong purpose file is rejected")
    void shouldRejectFileOwnershipOrPurposeMismatch() throws Exception {
        String patient1Token = getAuthToken("p_rx_owner1@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        String patient2Token = getAuthToken("p_rx_owner2@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        UUID p1FileId = uploadFile(patient1Token, FilePurpose.PRESCRIPTION);
        UUID p2NicFileId = uploadFile(patient2Token, FilePurpose.NIC);
        MedicineCatalog med = catalogRepository.findByCode("CVD-02").orElseThrow();

        // Patient 2 attempts to use Patient 1's file
        CreatePrescriptionRequest theftReq = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now())
                .fileIds(List.of(p1FileId))
                .items(List.of(PrescriptionItemRequest.builder()
                        .catalogId(med.getId())
                        .strengthValue(new BigDecimal("10"))
                        .strengthUnit("mg")
                        .dosageForm(DosageForm.TABLET)
                        .quantity(30)
                        .quantityUnit(QuantityUnit.TABLET)
                        .build()))
                .build();

        mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + patient2Token)
                        .content(objectMapper.writeValueAsString(theftReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("does not belong to the submitting patient")));

        // Patient 2 attempts to use their own NIC file for a prescription
        CreatePrescriptionRequest wrongPurposeReq = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now())
                .fileIds(List.of(p2NicFileId))
                .items(List.of(PrescriptionItemRequest.builder()
                        .catalogId(med.getId())
                        .strengthValue(new BigDecimal("10"))
                        .strengthUnit("mg")
                        .dosageForm(DosageForm.TABLET)
                        .quantity(30)
                        .quantityUnit(QuantityUnit.TABLET)
                        .build()))
                .build();

        mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + patient2Token)
                        .content(objectMapper.writeValueAsString(wrongPurposeReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("purpose must be PRESCRIPTION")));
    }

    @Test
    @DisplayName("A donor cannot submit a prescription (role gate)")
    void shouldRejectDonorSubmittingPrescription() throws Exception {
        String donorToken = getAuthToken("donor_no_rx@capsule.lk", "StrongPass123!", UserRole.DONOR);
        MedicineCatalog med = catalogRepository.findByCode("CVD-02").orElseThrow();

        CreatePrescriptionRequest request = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now())
                .fileIds(List.of(UUID.randomUUID()))
                .items(List.of(PrescriptionItemRequest.builder()
                        .catalogId(med.getId())
                        .strengthValue(new BigDecimal("10"))
                        .strengthUnit("mg")
                        .dosageForm(DosageForm.TABLET)
                        .quantity(30)
                        .quantityUnit(QuantityUnit.TABLET)
                        .build()))
                .build();

        mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + donorToken)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Patient cannot read another patient's prescription (returns 404)")
    void shouldPreventPatientReadingAnotherPrescription() throws Exception {
        String patient1Token = getAuthToken("p_read_1@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        String patient2Token = getAuthToken("p_read_2@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        UUID fileId = uploadFile(patient1Token, FilePurpose.PRESCRIPTION);
        MedicineCatalog med = catalogRepository.findByCode("CVD-02").orElseThrow();

        CreatePrescriptionRequest request = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now())
                .fileIds(List.of(fileId))
                .items(List.of(PrescriptionItemRequest.builder()
                        .catalogId(med.getId())
                        .strengthValue(new BigDecimal("10"))
                        .strengthUnit("mg")
                        .dosageForm(DosageForm.TABLET)
                        .quantity(30)
                        .quantityUnit(QuantityUnit.TABLET)
                        .build()))
                .build();

        MvcResult createRes = mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + patient1Token)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        String rxId = objectMapper.readValue(createRes.getResponse().getContentAsString(), Map.class).get("id").toString();

        // Patient 2 attempts to read Patient 1's prescription
        mockMvc.perform(get("/api/v1/patient/prescriptions/" + rxId)
                        .header("Authorization", "Bearer " + patient2Token))
                .andExpect(status().isNotFound());

        // Patient 1 can read their own prescription
        mockMvc.perform(get("/api/v1/patient/prescriptions/" + rxId)
                        .header("Authorization", "Bearer " + patient1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(rxId));
    }

    @Test
    @DisplayName("Prescription with 0 items is rejected")
    void shouldRejectZeroItemsPrescription() throws Exception {
        String token = getAuthToken("p_rx_zero_items@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        UUID fileId = uploadFile(token, FilePurpose.PRESCRIPTION);

        CreatePrescriptionRequest request = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now())
                .fileIds(List.of(fileId))
                .items(List.of()) // 0 items
                .build();

        mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Prescription with more than 10 items is rejected")
    void shouldRejectMoreThanTenItemsPrescription() throws Exception {
        String token = getAuthToken("p_rx_eleven_items@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        UUID fileId = uploadFile(token, FilePurpose.PRESCRIPTION);
        MedicineCatalog med = catalogRepository.findByCode("CVD-02").orElseThrow();

        // Build 11 items
        List<PrescriptionItemRequest> items = java.util.stream.IntStream.range(0, 11)
                .mapToObj(i -> PrescriptionItemRequest.builder()
                        .catalogId(med.getId())
                        .strengthValue(new BigDecimal("10"))
                        .strengthUnit("mg")
                        .dosageForm(DosageForm.TABLET)
                        .quantity(10)
                        .quantityUnit(QuantityUnit.TABLET)
                        .build())
                .toList();

        CreatePrescriptionRequest request = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now())
                .fileIds(List.of(fileId))
                .items(items)
                .build();

        mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Combination medicine requires strength_label and rejects value/unit")
    void shouldRequireStrengthLabelAndRejectValueUnitForCombinationMedicine() throws Exception {
        String token = getAuthToken("p_rx_combo@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        UUID fileId = uploadFile(token, FilePurpose.PRESCRIPTION);
        MedicineCatalog comboMed = catalogRepository.findByCode("CVD-01").orElseThrow(); // Sacubitril / Valsartan
        assertThat(comboMed.isCombination()).isTrue();

        // 1. Combination with value/unit provided must be rejected
        CreatePrescriptionRequest requestWithValueUnit = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now())
                .fileIds(List.of(fileId))
                .items(List.of(PrescriptionItemRequest.builder()
                        .catalogId(comboMed.getId())
                        .strengthValue(new BigDecimal("100"))
                        .strengthUnit("mg")
                        .dosageForm(DosageForm.TABLET)
                        .quantity(30)
                        .quantityUnit(QuantityUnit.TABLET)
                        .build()))
                .build();

        mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(requestWithValueUnit)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Combination products must use strength_label")));

        // 2. Combination with valid strength_label succeeds
        CreatePrescriptionRequest validComboReq = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now())
                .fileIds(List.of(fileId))
                .items(List.of(PrescriptionItemRequest.builder()
                        .catalogId(comboMed.getId())
                        .strengthLabel("sacubitril49mg+valsartan51mg")
                        .dosageForm(DosageForm.TABLET)
                        .quantity(30)
                        .quantityUnit(QuantityUnit.TABLET)
                        .build()))
                .build();

        mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(validComboReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].strengthLabel").value("sacubitril49mg+valsartan51mg"));
    }

    @Test
    @DisplayName("Non-combination medicine rejects strength_label")
    void shouldRejectStrengthLabelForNonCombinationMedicine() throws Exception {
        String token = getAuthToken("p_rx_noncombo@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        UUID fileId = uploadFile(token, FilePurpose.PRESCRIPTION);
        MedicineCatalog nonComboMed = catalogRepository.findByCode("CVD-02").orElseThrow();
        assertThat(nonComboMed.isCombination()).isFalse();

        CreatePrescriptionRequest request = CreatePrescriptionRequest.builder()
                .issuedDate(LocalDate.now())
                .fileIds(List.of(fileId))
                .items(List.of(PrescriptionItemRequest.builder()
                        .catalogId(nonComboMed.getId())
                        .strengthLabel("dapagliflozin10mg") // Not allowed for non-combination
                        .dosageForm(DosageForm.TABLET)
                        .quantity(30)
                        .quantityUnit(QuantityUnit.TABLET)
                        .build()))
                .build();

        mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Non-combination products must use strength_value and strength_unit")));
    }
}
