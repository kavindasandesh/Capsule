package com.capsule.admin;

import com.capsule.domain.*;
import com.capsule.dto.*;
import com.capsule.repository.*;
import com.capsule.service.AuditService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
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
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AdminVerificationIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_admin_test")
            .withUsername("capsule_admin_user")
            .withPassword("capsule_admin_pass");

    private static final String TEST_JWT_SECRET = "capsule-super-secure-jwt-secret-key-32-bytes-long-min!";
    private static final String TEST_FILE_KEY = "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=";

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("admin.email", () -> "admin_verif@capsule.lk");
        registry.add("admin.password", () -> "AdminSecurePass2026!");
        registry.add("capsule.security.jwt.secret", () -> TEST_JWT_SECRET);
        registry.add("capsule.security.file-encryption-key", () -> TEST_FILE_KEY);
        registry.add("capsule.storage.path", () -> "./target/test-storage-admin");
        registry.add("capsule.listing.min-shelf-life-months", () -> 6);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private StoredFileRepository storedFileRepository;

    @Autowired
    private MedicineCatalogRepository catalogRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private DoctorConfirmationRepository doctorConfirmationRepository;

    @Autowired
    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    @MockitoSpyBean
    private AuditService auditService;

    private static final byte[] VALID_PDF = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF".getBytes();
    private static final byte[] VALID_JPEG = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 0x4A, 0x46, 0x49, 0x46};

    private String getAdminToken() throws Exception {
        LoginRequest login = LoginRequest.builder()
                .email("admin_verif@capsule.lk")
                .password("AdminSecurePass2026!")
                .build();
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login))).andReturn();
        return objectMapper.readValue(res.getResponse().getContentAsString(), AuthResponse.class).getAccessToken();
    }

    private String getUserToken(String email, String password, UserRole role, String councilRegNo, boolean approve) throws Exception {
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            if (role == UserRole.ADMIN) {
                user = User.builder()
                        .email(email)
                        .passwordHash(passwordEncoder.encode(password))
                        .fullName("Peer Admin")
                        .role(UserRole.ADMIN)
                        .verificationStatus(VerificationStatus.APPROVED)
                        .build();
                user = userRepository.save(user);
            } else {
                RegisterRequest reg = RegisterRequest.builder()
                        .email(email)
                        .password(password)
                        .fullName("Dr / User " + role)
                        .role(role)
                        .donorType(role == UserRole.DONOR ? DonorType.INDIVIDUAL : null)
                        .doctorCouncilRegNo(councilRegNo)
                        .build();

                mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)));

                user = userRepository.findByEmail(email).orElseThrow();
            }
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

    private void uploadTestFile(UUID userId, FilePurpose purpose) {
        StoredFile file = StoredFile.builder()
                .id(UUID.randomUUID())
                .ownerId(userId)
                .purpose(purpose)
                .originalName(purpose.name().toLowerCase() + ".pdf")
                .contentType("application/pdf")
                .sizeBytes(1024L)
                .storageKey("key-" + UUID.randomUUID())
                .encryptionIv(new byte[12])
                .build();
        storedFileRepository.save(file);
    }

    private UUID createTestPrescription(String patientToken) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "rx.pdf", "application/pdf", VALID_PDF);
        MvcResult fileRes = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", FilePurpose.PRESCRIPTION.name())
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isCreated())
                .andReturn();
        UUID fileId = UUID.fromString(objectMapper.readValue(fileRes.getResponse().getContentAsString(), Map.class).get("id").toString());

        MedicineCatalog med = catalogRepository.findByCode("CVD-04").orElseThrow();
        CreatePrescriptionRequest req = CreatePrescriptionRequest.builder()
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

        MvcResult rxRes = mockMvc.perform(post("/api/v1/patient/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + patientToken)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        return UUID.fromString(objectMapper.readValue(rxRes.getResponse().getContentAsString(), Map.class).get("id").toString());
    }

    private UUID createTestListing(String donorToken, String catalogCode, DosageForm form, QuantityUnit unit) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "med.jpg", "image/jpeg", VALID_JPEG);
        MvcResult fileRes = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", FilePurpose.MEDICINE_PHOTO.name())
                        .header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isCreated())
                .andReturn();
        UUID photoId = UUID.fromString(objectMapper.readValue(fileRes.getResponse().getContentAsString(), Map.class).get("id").toString());

        MedicineCatalog med = catalogRepository.findByCode(catalogCode).orElseThrow();
        CreateListingRequest req = CreateListingRequest.builder()
                .catalogId(med.getId())
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("mg")
                .dosageForm(form)
                .quantityTotal(30)
                .quantityUnit(unit)
                .expiryDate(LocalDate.now().plusMonths(12))
                .listingType(ListingType.DONATE)
                .photoFileIds(List.of(photoId))
                .build();

        MvcResult listRes = mockMvc.perform(post("/api/v1/donor/listings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + donorToken)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        return UUID.fromString(objectMapper.readValue(listRes.getResponse().getContentAsString(), Map.class).get("id").toString());
    }

    @Test
    @DisplayName("Admin can view pending users, approve a user with NIC, and verify audit row is written")
    void shouldAllowAdminToApproveUserAndAuditAction() throws Exception {
        String adminToken = getAdminToken();
        getUserToken("pending_patient@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, false);
        User pendingUser = userRepository.findByEmail("pending_patient@capsule.lk").orElseThrow();
        assertThat(pendingUser.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);

        uploadTestFile(pendingUser.getId(), FilePurpose.NIC);

        // 1. List pending users
        mockMvc.perform(get("/api/v1/admin/users/pending")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        // 2. Approve user
        mockMvc.perform(post("/api/v1/admin/users/" + pendingUser.getId() + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.verifiedBy").isNotEmpty());

        // 3. Verify audit log entry
        List<AuditLog> logs = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("users", pendingUser.getId());
        assertThat(logs).isNotEmpty();
        assertThat(logs.get(0).getAction()).isEqualTo("USER_APPROVE");
    }

    @Test
    @DisplayName("Admin can reject a user with mandatory reason and verify audit row is written")
    void shouldAllowAdminToRejectUserWithReasonAndAuditAction() throws Exception {
        String adminToken = getAdminToken();
        getUserToken("rejected_user@capsule.lk", "StrongPass123!", UserRole.DONOR, null, false);
        User pendingUser = userRepository.findByEmail("rejected_user@capsule.lk").orElseThrow();

        ReasonRequest reason = ReasonRequest.builder().reason("Incomplete pharmacy license documentation").build();

        mockMvc.perform(post("/api/v1/admin/users/" + pendingUser.getId() + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(reason)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Incomplete pharmacy license documentation"));

        List<AuditLog> logs = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("users", pendingUser.getId());
        assertThat(logs).isNotEmpty();
        assertThat(logs.get(0).getAction()).isEqualTo("USER_REJECT");
    }

    @Test
    @DisplayName("Admin can block and unblock a user and verify audit rows are written")
    void shouldAllowAdminToBlockAndUnblockUserAndAuditAction() throws Exception {
        String adminToken = getAdminToken();
        getUserToken("user_to_block@capsule.lk", "StrongPass123!", UserRole.DONOR, null, true);
        User user = userRepository.findByEmail("user_to_block@capsule.lk").orElseThrow();

        // 1. Block user
        ReasonRequest blockReason = ReasonRequest.builder().reason("Fraudulent listing detected").build();
        mockMvc.perform(post("/api/v1/admin/users/" + user.getId() + "/block")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(blockReason)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(true));

        // 2. Unblock user
        mockMvc.perform(post("/api/v1/admin/users/" + user.getId() + "/unblock")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(false));

        List<AuditLog> logs = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("users", user.getId());
        assertThat(logs).hasSizeGreaterThanOrEqualTo(2);
        assertThat(logs.stream().map(AuditLog::getAction)).contains("USER_BLOCK", "USER_UNBLOCK");
    }

    @Test
    @DisplayName("Admin can approve and reject prescriptions and verify audit rows are written")
    void shouldAllowAdminToApproveAndRejectPrescriptions() throws Exception {
        String adminToken = getAdminToken();
        String patientToken = getUserToken("patient_rx_admin@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, true);

        // 1. Approve flow
        UUID rx1Id = createTestPrescription(patientToken);
        mockMvc.perform(get("/api/v1/admin/prescriptions/pending")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/admin/prescriptions/" + rx1Id + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        List<AuditLog> logs1 = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("prescriptions", rx1Id);
        assertThat(logs1).isNotEmpty();
        assertThat(logs1.get(0).getAction()).isEqualTo("PRESCRIPTION_APPROVE");

        // 2. Reject flow
        UUID rx2Id = createTestPrescription(patientToken);
        ReasonRequest reason = ReasonRequest.builder().reason("Prescription image illegible").build();
        mockMvc.perform(post("/api/v1/admin/prescriptions/" + rx2Id + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(reason)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Prescription image illegible"));

        List<AuditLog> logs2 = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("prescriptions", rx2Id);
        assertThat(logs2).isNotEmpty();
        assertThat(logs2.get(0).getAction()).isEqualTo("PRESCRIPTION_REJECT");
    }

    @Test
    @DisplayName("Admin can request doctor confirmation on a prescription and doctor can confirm or reject it")
    void shouldHandleDoctorConfirmationFlow() throws Exception {
        String adminToken = getAdminToken();
        String patientToken = getUserToken("patient_doc_rx@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, true);
        String doctorToken = getUserToken("dr_saman@capsule.lk", "StrongPass123!", UserRole.DOCTOR, "SLMC-8877", true);
        User doctor = userRepository.findByEmail("dr_saman@capsule.lk").orElseThrow();

        UUID rxId = createTestPrescription(patientToken);

        // 1. Admin requests doctor confirmation
        RequestDoctorConfirmationRequest req = RequestDoctorConfirmationRequest.builder()
                .doctorId(doctor.getId())
                .note("Please verify dosage appropriateness for patient")
                .build();

        MvcResult confirmReqRes = mockMvc.perform(post("/api/v1/admin/prescriptions/" + rxId + "/request-doctor-confirmation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.doctorId").value(doctor.getId().toString()))
                .andReturn();

        UUID confId = UUID.fromString(objectMapper.readValue(confirmReqRes.getResponse().getContentAsString(), Map.class).get("id").toString());

        // 2. Doctor views pending confirmations
        mockMvc.perform(get("/api/v1/doctor/confirmations/pending")
                        .header("Authorization", "Bearer " + doctorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content[0].id").value(confId.toString()));

        // 3. Doctor confirms request
        DoctorDecisionRequest decision = DoctorDecisionRequest.builder().note("Dosage confirmed safe").build();
        mockMvc.perform(post("/api/v1/doctor/confirmations/" + confId + "/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + doctorToken)
                        .content(objectMapper.writeValueAsString(decision)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.note").value("Dosage confirmed safe"));

        DoctorConfirmation saved = doctorConfirmationRepository.findById(confId).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(DoctorConfirmationStatus.CONFIRMED);
    }

    @Test
    @DisplayName("Class D listing approval is refused until special-risk is verified by admin")
    void shouldRefuseClassDApprovalUntilSpecialRiskVerified() throws Exception {
        String adminToken = getAdminToken();
        String donorToken = getUserToken("donor_class_d@capsule.lk", "StrongPass123!", UserRole.DONOR, null, true);

        // ONC-25 Lenalidomide is Class D, CAPSULE
        UUID listingId = createTestListing(donorToken, "ONC-25", DosageForm.CAPSULE, QuantityUnit.CAPSULE);

        // 1. Attempt to approve directly -> must be refused
        mockMvc.perform(post("/api/v1/admin/listings/" + listingId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("special-risk verification")));

        // 2. Admin verifies special risk
        mockMvc.perform(post("/api/v1/admin/listings/" + listingId + "/verify-special-risk")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specialRiskVerified").value(true));

        // 3. Now approval succeeds
        mockMvc.perform(post("/api/v1/admin/listings/" + listingId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        List<AuditLog> logs = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("listings", listingId);
        assertThat(logs.stream().map(AuditLog::getAction))
                .contains("LISTING_VERIFY_SPECIAL_RISK", "LISTING_APPROVE");
    }

    @Test
    @DisplayName("Admin can reject a listing with reason and verify audit row is written")
    void shouldAllowAdminToRejectListingWithReason() throws Exception {
        String adminToken = getAdminToken();
        String donorToken = getUserToken("donor_rej_list@capsule.lk", "StrongPass123!", UserRole.DONOR, null, true);

        UUID listingId = createTestListing(donorToken, "CVD-04", DosageForm.TABLET, QuantityUnit.TABLET);

        ReasonRequest reason = ReasonRequest.builder().reason("Batch number does not match packaging photo").build();
        mockMvc.perform(post("/api/v1/admin/listings/" + listingId + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(reason)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Batch number does not match packaging photo"));

        List<AuditLog> logs = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("listings", listingId);
        assertThat(logs).isNotEmpty();
        assertThat(logs.get(0).getAction()).isEqualTo("LISTING_REJECT");
    }

    @Test
    @DisplayName("Admin can query filterable audit logs endpoint")
    void shouldAllowAdminToQueryFilterableAuditLogs() throws Exception {
        String adminToken = getAdminToken();

        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    @DisplayName("Non-admin receives 403 Forbidden on admin verification endpoints")
    void shouldRejectNonAdminAccessToAdminEndpoints() throws Exception {
        String patientToken = getUserToken("patient_forbidden@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, true);

        mockMvc.perform(get("/api/v1/admin/users/pending")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Unauthenticated request receives 401 Unauthorized on admin verification endpoints")
    void shouldRejectUnauthenticatedAccessToAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/admin/users/pending"))
                .andExpect(status().isUnauthorized());
    }

    // ==========================================
    // PHASE 4 REVIEW ENHANCEMENT TESTS
    // ==========================================

    @Test
    @DisplayName("Audit atomicity: when audit insert fails, admin action rolls back and user stays PENDING")
    void shouldRollbackAdminActionWhenAuditInsertFails() throws Exception {
        String adminToken = getAdminToken();
        getUserToken("atomic_patient@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, false);
        User user = userRepository.findByEmail("atomic_patient@capsule.lk").orElseThrow();

        uploadTestFile(user.getId(), FilePurpose.NIC);

        doThrow(new RuntimeException("Simulated audit write failure"))
                .when(auditService).record(any(), any(), any(), any(), any());

        try {
            mockMvc.perform(post("/api/v1/admin/users/" + user.getId() + "/approve")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isInternalServerError());
        } finally {
            reset(auditService);
        }

        // Proves transaction was rolled back: user is still PENDING
        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertThat(reloaded.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(reloaded.getVerifiedBy()).isNull();
        assertThat(reloaded.getVerifiedAt()).isNull();
    }

    @Test
    @DisplayName("Audit details contain only IDs, action name, and decision reason (never request bodies, NIC, passwords, tokens)")
    void shouldSanitizeAuditDetailsToContainOnlyIdsActionAndReason() throws Exception {
        String adminToken = getAdminToken();
        getUserToken("audit_sanitize_user@capsule.lk", "StrongPass123!", UserRole.DONOR, null, false);
        User user = userRepository.findByEmail("audit_sanitize_user@capsule.lk").orElseThrow();

        String reasonText = "Incomplete license documentation provided";
        ReasonRequest reason = ReasonRequest.builder().reason(reasonText).build();

        mockMvc.perform(post("/api/v1/admin/users/" + user.getId() + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(reason)))
                .andExpect(status().isOk());

        List<AuditLog> logs = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("users", user.getId());
        assertThat(logs).isNotEmpty();
        AuditLog logEntry = logs.get(0);

        Map<String, Object> details = objectMapper.readValue(logEntry.getDetails(), new TypeReference<>() {});
        assertThat(details).containsOnlyKeys("action", "adminId", "entityId", "reason");
        assertThat(details.get("action")).isEqualTo("USER_REJECT");
        assertThat(details.get("reason")).isEqualTo(reasonText);
        assertThat(logEntry.getDetails()).doesNotContain("StrongPass123!");
        assertThat(logEntry.getDetails()).doesNotContain("password");
        assertThat(logEntry.getDetails()).doesNotContain("token");
        assertThat(logEntry.getDetails()).doesNotContain("nicNumber");
    }

    @Test
    @DisplayName("Admin can list verification documents via GET /api/v1/admin/users/{id}/files")
    void shouldAllowAdminToListUserFiles() throws Exception {
        String adminToken = getAdminToken();
        getUserToken("user_with_files@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, false);
        User user = userRepository.findByEmail("user_with_files@capsule.lk").orElseThrow();

        uploadTestFile(user.getId(), FilePurpose.NIC);

        mockMvc.perform(get("/api/v1/admin/users/" + user.getId() + "/files")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].purpose").value("NIC"))
                .andExpect(jsonPath("$[0].contentType").value("application/pdf"));
    }

    @Test
    @DisplayName("Approving a user requires at least one NIC file; PHARMACY donors also require PHARMACY_LICENSE")
    void shouldEnforceVerificationDocumentRequirementsOnUserApproval() throws Exception {
        String adminToken = getAdminToken();

        // 1. Patient without NIC file cannot be approved
        getUserToken("patient_no_nic@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, false);
        User patient = userRepository.findByEmail("patient_no_nic@capsule.lk").orElseThrow();

        mockMvc.perform(post("/api/v1/admin/users/" + patient.getId() + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("NIC file is required")));

        uploadTestFile(patient.getId(), FilePurpose.NIC);
        mockMvc.perform(post("/api/v1/admin/users/" + patient.getId() + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("APPROVED"));

        // 2. PHARMACY donor with only NIC cannot be approved without PHARMACY_LICENSE
        RegisterRequest pharmReq = RegisterRequest.builder()
                .email("pharm_no_license@capsule.lk")
                .password("StrongPass123!")
                .fullName("City Pharmacy")
                .role(UserRole.DONOR)
                .donorType(DonorType.PHARMACY)
                .pharmacyName("City Pharmacy")
                .pharmacyRegistrationNo("REG-1234")
                .pharmacyLicenseNo("LIC-9876")
                .build();
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pharmReq)))
                .andExpect(status().isCreated());
        User pharmacyUser = userRepository.findByEmail("pharm_no_license@capsule.lk").orElseThrow();

        uploadTestFile(pharmacyUser.getId(), FilePurpose.NIC);
        mockMvc.perform(post("/api/v1/admin/users/" + pharmacyUser.getId() + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("PHARMACY_LICENSE file is required")));

        uploadTestFile(pharmacyUser.getId(), FilePurpose.PHARMACY_LICENSE);
        mockMvc.perform(post("/api/v1/admin/users/" + pharmacyUser.getId() + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("APPROVED"));
    }

    @Test
    @DisplayName("Reject endpoints for users, prescriptions, and listings require non-blank reason")
    void shouldRequireNonBlankReasonOnRejectEndpoints() throws Exception {
        String adminToken = getAdminToken();
        String patientToken = getUserToken("patient_rej_test@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, true);
        User patient = userRepository.findByEmail("patient_rej_test@capsule.lk").orElseThrow();
        UUID rxId = createTestPrescription(patientToken);

        String donorToken = getUserToken("donor_rej_test@capsule.lk", "StrongPass123!", UserRole.DONOR, null, true);
        UUID listingId = createTestListing(donorToken, "CVD-04", DosageForm.TABLET, QuantityUnit.TABLET);

        ReasonRequest blankReason = ReasonRequest.builder().reason("   ").build();

        // 1. Reject user with blank reason -> 400
        mockMvc.perform(post("/api/v1/admin/users/" + patient.getId() + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(blankReason)))
                .andExpect(status().isBadRequest());

        // 2. Reject prescription with blank reason -> 400
        mockMvc.perform(post("/api/v1/admin/prescriptions/" + rxId + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(blankReason)))
                .andExpect(status().isBadRequest());

        // 3. Reject listing with blank reason -> 400
        mockMvc.perform(post("/api/v1/admin/listings/" + listingId + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(blankReason)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Blocking revokes all refresh tokens; admins cannot block themselves or another ADMIN")
    void shouldEnforceBlockRulesAndRevokeRefreshTokens() throws Exception {
        String adminToken = getAdminToken();
        User admin = userRepository.findByEmail("admin_verif@capsule.lk").orElseThrow();

        // 1. Admin cannot block themselves
        ReasonRequest reason = ReasonRequest.builder().reason("Self block attempt").build();
        mockMvc.perform(post("/api/v1/admin/users/" + admin.getId() + "/block")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(reason)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("cannot block their own account")));

        // 2. Admin cannot block another ADMIN
        getUserToken("peer_admin@capsule.lk", "StrongPass123!", UserRole.ADMIN, null, true);
        User peerAdmin = userRepository.findByEmail("peer_admin@capsule.lk").orElseThrow();
        mockMvc.perform(post("/api/v1/admin/users/" + peerAdmin.getId() + "/block")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(reason)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("cannot block another administrator")));

        // 3. Blocking a user revokes all their refresh tokens
        getUserToken("target_to_block@capsule.lk", "StrongPass123!", UserRole.DONOR, null, true);
        User targetUser = userRepository.findByEmail("target_to_block@capsule.lk").orElseThrow();

        assertThat(refreshTokenRepository.findByUserId(targetUser.getId())).isNotEmpty();

        mockMvc.perform(post("/api/v1/admin/users/" + targetUser.getId() + "/block")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(reason)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(true));

        assertThat(refreshTokenRepository.findByUserId(targetUser.getId())).isEmpty();
    }

    @Test
    @DisplayName("verified_by and verified_at are set on approve and reject for users, prescriptions and listings, and special_risk_verified_by/at for Class D")
    void shouldSetVerifiedByAndVerifiedAtAcrossEntities() throws Exception {
        String adminToken = getAdminToken();
        User admin = userRepository.findByEmail("admin_verif@capsule.lk").orElseThrow();

        // 1. User approve & reject
        getUserToken("u_verif_app@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, false);
        User uApp = userRepository.findByEmail("u_verif_app@capsule.lk").orElseThrow();
        uploadTestFile(uApp.getId(), FilePurpose.NIC);
        mockMvc.perform(post("/api/v1/admin/users/" + uApp.getId() + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verifiedBy").value(admin.getId().toString()))
                .andExpect(jsonPath("$.verifiedAt").isNotEmpty());

        getUserToken("u_verif_rej@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, false);
        User uRej = userRepository.findByEmail("u_verif_rej@capsule.lk").orElseThrow();
        mockMvc.perform(post("/api/v1/admin/users/" + uRej.getId() + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(ReasonRequest.builder().reason("Invalid info").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verifiedBy").value(admin.getId().toString()))
                .andExpect(jsonPath("$.verifiedAt").isNotEmpty());

        // 2. Prescription approve & reject
        String patToken = getUserToken("pat_rx_verif@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, true);
        UUID rxAppId = createTestPrescription(patToken);
        mockMvc.perform(post("/api/v1/admin/prescriptions/" + rxAppId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verifiedBy").value(admin.getId().toString()))
                .andExpect(jsonPath("$.verifiedAt").isNotEmpty());

        UUID rxRejId = createTestPrescription(patToken);
        mockMvc.perform(post("/api/v1/admin/prescriptions/" + rxRejId + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(ReasonRequest.builder().reason("Illegible").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verifiedBy").value(admin.getId().toString()))
                .andExpect(jsonPath("$.verifiedAt").isNotEmpty());

        // 3. Listing approve & reject
        String donToken = getUserToken("don_list_verif@capsule.lk", "StrongPass123!", UserRole.DONOR, null, true);
        UUID listAppId = createTestListing(donToken, "CVD-04", DosageForm.TABLET, QuantityUnit.TABLET);
        mockMvc.perform(post("/api/v1/admin/listings/" + listAppId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verifiedBy").value(admin.getId().toString()))
                .andExpect(jsonPath("$.verifiedAt").isNotEmpty());

        UUID listRejId = createTestListing(donToken, "CVD-04", DosageForm.TABLET, QuantityUnit.TABLET);
        mockMvc.perform(post("/api/v1/admin/listings/" + listRejId + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(ReasonRequest.builder().reason("Damaged package").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verifiedBy").value(admin.getId().toString()))
                .andExpect(jsonPath("$.verifiedAt").isNotEmpty());

        // 4. Class D special-risk verified_by and verified_at
        UUID listDId = createTestListing(donToken, "ONC-25", DosageForm.CAPSULE, QuantityUnit.CAPSULE);
        mockMvc.perform(post("/api/v1/admin/listings/" + listDId + "/verify-special-risk")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specialRiskVerifiedBy").value(admin.getId().toString()))
                .andExpect(jsonPath("$.specialRiskVerifiedAt").isNotEmpty());
    }

    @Test
    @DisplayName("Admin pending-listings response includes warning flag when catalog entry's nmra_status is UNKNOWN")
    void shouldIncludeWarningFlagWhenNmraStatusIsUnknown() throws Exception {
        String adminToken = getAdminToken();
        String donToken = getUserToken("don_nmra_warn@capsule.lk", "StrongPass123!", UserRole.DONOR, null, true);

        // CVD-04 has nmra_status = UNKNOWN
        UUID listingId = createTestListing(donToken, "CVD-04", DosageForm.TABLET, QuantityUnit.TABLET);

        mockMvc.perform(get("/api/v1/admin/listings/pending")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == '" + listingId + "')].nmraWarning").value(true));
    }

    @Test
    @DisplayName("Doctor confirmations: target doctor must be APPROVED DOCTOR; duplicate pending returns 409; cannot approve prescription while confirmation is pending (409)")
    void shouldEnforceDoctorConfirmationValidationAndPendingRestrictions() throws Exception {
        String adminToken = getAdminToken();
        String patientToken = getUserToken("pat_doc_conf_test@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, true);
        UUID rxId = createTestPrescription(patientToken);

        // 1. Target doctor must be an APPROVED DOCTOR
        getUserToken("pending_dr@capsule.lk", "StrongPass123!", UserRole.DOCTOR, "SLMC-0011", false);
        User pendingDoctor = userRepository.findByEmail("pending_dr@capsule.lk").orElseThrow();

        RequestDoctorConfirmationRequest reqPending = RequestDoctorConfirmationRequest.builder()
                .doctorId(pendingDoctor.getId())
                .note("Please verify")
                .build();
        mockMvc.perform(post("/api/v1/admin/prescriptions/" + rxId + "/request-doctor-confirmation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(reqPending)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("approved DOCTOR")));

        // 2. Approved doctor request succeeds
        getUserToken("approved_dr@capsule.lk", "StrongPass123!", UserRole.DOCTOR, "SLMC-0022", true);
        User approvedDoctor = userRepository.findByEmail("approved_dr@capsule.lk").orElseThrow();

        RequestDoctorConfirmationRequest reqApproved = RequestDoctorConfirmationRequest.builder()
                .doctorId(approvedDoctor.getId())
                .note("Please check safety")
                .build();
        mockMvc.perform(post("/api/v1/admin/prescriptions/" + rxId + "/request-doctor-confirmation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(reqApproved)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));

        // 3. Duplicate pending request for the same target and doctor returns 409
        mockMvc.perform(post("/api/v1/admin/prescriptions/" + rxId + "/request-doctor-confirmation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(reqApproved)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("already exists")));

        // 4. Admin cannot approve prescription while doctor confirmation is pending -> 409
        mockMvc.perform(post("/api/v1/admin/prescriptions/" + rxId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("doctor confirmation is pending")));
    }

    @Test
    @DisplayName("Admin user list and get detail: filterable by status/role, paginated, and enforces admin-only access")
    void shouldAllowAdminToListAndFilterUsersWithPaginationAndEnforceAdminOnly() throws Exception {
        String adminToken = getAdminToken();
        String patientToken = getUserToken("pat_list_filter@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, true);
        User patientUser = userRepository.findByEmail("pat_list_filter@capsule.lk").orElseThrow();

        // 1. Non-admin access to GET /api/v1/admin/users returns 403
        mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());

        // 2. Admin access with pagination and filters
        mockMvc.perform(get("/api/v1/admin/users")
                        .param("status", "APPROVED")
                        .param("role", "PATIENT")
                        .param("page", "0")
                        .param("size", "10")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", notNullValue()))
                .andExpect(jsonPath("$.pageNumber").value(0))
                .andExpect(jsonPath("$.pageSize").value(10));

        // 3. Admin get user detail
        mockMvc.perform(get("/api/v1/admin/users/" + patientUser.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(patientUser.getId().toString()))
                .andExpect(jsonPath("$.email").value(patientUser.getEmail()));

        // 4. Nonexistent user -> 404
        mockMvc.perform(get("/api/v1/admin/users/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Admin prescription list and get detail: filterable by status, paginated, and enforces admin-only access")
    void shouldAllowAdminToListAndFilterPrescriptionsWithPaginationAndEnforceAdminOnly() throws Exception {
        String adminToken = getAdminToken();
        String patientToken = getUserToken("pat_rx_admin_list@capsule.lk", "StrongPass123!", UserRole.PATIENT, null, true);
        UUID rxId = createTestPrescription(patientToken);

        // 1. Non-admin access to GET /api/v1/admin/prescriptions returns 403
        mockMvc.perform(get("/api/v1/admin/prescriptions")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());

        // 2. Admin access with pagination and status filter
        mockMvc.perform(get("/api/v1/admin/prescriptions")
                        .param("status", "PENDING")
                        .param("page", "0")
                        .param("size", "10")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", notNullValue()))
                .andExpect(jsonPath("$.pageNumber").value(0))
                .andExpect(jsonPath("$.pageSize").value(10));

        // 3. Admin get prescription detail
        mockMvc.perform(get("/api/v1/admin/prescriptions/" + rxId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(rxId.toString()))
                .andExpect(jsonPath("$.status").value("PENDING"));

        // 4. Nonexistent prescription -> 404
        mockMvc.perform(get("/api/v1/admin/prescriptions/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Admin listing list and get detail: filterable by status, paginated, and enforces admin-only access")
    void shouldAllowAdminToListAndFilterListingsWithPaginationAndEnforceAdminOnly() throws Exception {
        String adminToken = getAdminToken();
        String donToken = getUserToken("don_list_admin_queue@capsule.lk", "StrongPass123!", UserRole.DONOR, null, true);
        UUID listingId = createTestListing(donToken, "CVD-04", DosageForm.TABLET, QuantityUnit.TABLET);

        // 1. Non-admin access to GET /api/v1/admin/listings returns 403
        mockMvc.perform(get("/api/v1/admin/listings")
                        .header("Authorization", "Bearer " + donToken))
                .andExpect(status().isForbidden());

        // 2. Admin access with pagination and status filter
        mockMvc.perform(get("/api/v1/admin/listings")
                        .param("status", "PENDING")
                        .param("page", "0")
                        .param("size", "10")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", notNullValue()))
                .andExpect(jsonPath("$.pageNumber").value(0))
                .andExpect(jsonPath("$.pageSize").value(10));

        // 3. Admin get listing detail
        mockMvc.perform(get("/api/v1/admin/listings/" + listingId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(listingId.toString()))
                .andExpect(jsonPath("$.status").value("PENDING"));

        // 4. Nonexistent listing -> 404
        mockMvc.perform(get("/api/v1/admin/listings/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }
}
