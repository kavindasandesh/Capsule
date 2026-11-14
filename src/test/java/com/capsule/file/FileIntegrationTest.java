package com.capsule.file;

import com.capsule.domain.DonorType;
import com.capsule.domain.FilePurpose;
import com.capsule.domain.StoredFile;
import com.capsule.domain.User;
import com.capsule.domain.UserRole;
import com.capsule.dto.AuthResponse;
import com.capsule.dto.LoginRequest;
import com.capsule.dto.RegisterRequest;
import com.capsule.repository.AuditLogRepository;
import com.capsule.repository.StoredFileRepository;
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

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class FileIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_files_test")
            .withUsername("capsule_files_user")
            .withPassword("capsule_files_pass");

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
        registry.add("capsule.storage.path", () -> "./target/test-storage-files");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StoredFileRepository storedFileRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private com.capsule.repository.DoctorConfirmationRepository doctorConfirmationRepository;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private static final byte[] VALID_JPEG = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 0x4A, 0x46};
    private static final byte[] VALID_PNG  = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] VALID_PDF  = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF".getBytes();

    private String getAuthToken(String email, String password, UserRole role) throws Exception {
        if (!userRepository.existsByEmail(email)) {
            RegisterRequest reg = RegisterRequest.builder()
                    .email(email)
                    .password(password)
                    .fullName("User " + role)
                    .role(role)
                    .donorType(role == UserRole.DONOR ? DonorType.INDIVIDUAL : null)
                    .doctorCouncilRegNo(role == UserRole.DOCTOR ? "SLMC-12345" : null)
                    .build();
            mockMvc.perform(post("/api/v1/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(reg)));

            if (role == UserRole.DOCTOR) {
                User user = userRepository.findByEmail(email).orElseThrow();
                user.setVerificationStatus(com.capsule.domain.VerificationStatus.APPROVED);
                userRepository.save(user);
            }
        }
        LoginRequest login = LoginRequest.builder().email(email).password(password).build();
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login))).andReturn();
        return objectMapper.readValue(res.getResponse().getContentAsString(), AuthResponse.class).getAccessToken();
    }

    @Test
    @DisplayName("Upload valid JPEG succeeds and returns 201")
    void shouldUploadValidFileSuccessfully() throws Exception {
        String token = getAuthToken("patient_upload@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        MockMultipartFile file = new MockMultipartFile(
                "file", "prescription.jpg", "image/jpeg", VALID_JPEG);

        MvcResult result = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.purpose").value("PRESCRIPTION"))
                .andExpect(jsonPath("$.originalName").value("prescription.jpg"))
                .andReturn();

        Map<?, ?> resp = objectMapper.readValue(result.getResponse().getContentAsString(), Map.class);
        assertThat(resp.get("id")).isNotNull();
    }

    @Test
    @DisplayName("Filename with ../ is neutralized to prevent path traversal")
    void shouldNeutralizeFilenameWithPathTraversal() throws Exception {
        String token = getAuthToken("patient_traversal@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        MockMultipartFile file = new MockMultipartFile(
                "file", "../../../etc/passwd_prescription.jpg", "image/jpeg", VALID_JPEG);

        MvcResult result = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.originalName").value("passwd_prescription.jpg"))
                .andReturn();

        Map<?, ?> resp = objectMapper.readValue(result.getResponse().getContentAsString(), Map.class);
        assertThat(resp.get("originalName").toString()).doesNotContain("..");
        assertThat(resp.get("originalName").toString()).doesNotContain("/");
        assertThat(resp.get("originalName").toString()).doesNotContain("\\");
    }

    @Test
    @DisplayName("Size limit: 11 MB file upload is rejected")
    void shouldRejectFileExceedingSizeLimit() throws Exception {
        String token = getAuthToken("patient_size@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        // 11 MB payload with valid JPEG header
        byte[] elevenMb = new byte[11 * 1024 * 1024];
        System.arraycopy(VALID_JPEG, 0, elevenMb, 0, VALID_JPEG.length);

        MockMultipartFile file = new MockMultipartFile(
                "file", "large.jpg", "image/jpeg", elevenMb);

        mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("maximum allowed size")));
    }

    @Test
    @DisplayName("File stored on disk is encrypted, not plaintext")
    void shouldVerifyFileOnDiskIsNotPlaintext() throws Exception {
        String token = getAuthToken("patient_encrypt@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        // Known plaintext bytes with valid PDF header + readable secret text
        byte[] sensitiveData = ("%PDF-1.4\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF\nSUPER_SECRET_PATIENT_MEDICAL_HISTORY")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);

        MockMultipartFile file = new MockMultipartFile(
                "file", "secret_history.pdf", "application/pdf", sensitiveData);

        MvcResult result = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();

        UUID fileId = UUID.fromString(objectMapper.readValue(result.getResponse().getContentAsString(), Map.class).get("id").toString());
        StoredFile stored = storedFileRepository.findById(fileId).orElseThrow();

        // Read physical ciphertext file from disk
        String key = stored.getStorageKey();
        java.nio.file.Path diskPath = java.nio.file.Path.of("./target/test-storage-files", key.substring(0, 2), key);
        assertThat(java.nio.file.Files.exists(diskPath)).isTrue();

        byte[] diskBytes = java.nio.file.Files.readAllBytes(diskPath);
        assertThat(diskBytes).isNotEqualTo(sensitiveData);
        // Sensitive text must not appear anywhere in the ciphertext file on disk
        assertThat(new String(diskBytes, java.nio.charset.StandardCharsets.ISO_8859_1))
                .doesNotContain("SUPER_SECRET_PATIENT_MEDICAL_HISTORY");
    }

    @Test
    @DisplayName("Two uploads of the exact same content use different random IVs")
    void shouldUseDifferentIvsForIdenticalContentUploads() throws Exception {
        String token = getAuthToken("patient_iv@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        MockMultipartFile file1 = new MockMultipartFile(
                "file", "doc1.pdf", "application/pdf", VALID_PDF);
        MvcResult res1 = mockMvc.perform(multipart("/api/v1/files")
                        .file(file1)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();

        MockMultipartFile file2 = new MockMultipartFile(
                "file", "doc2.pdf", "application/pdf", VALID_PDF);
        MvcResult res2 = mockMvc.perform(multipart("/api/v1/files")
                        .file(file2)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();

        UUID fileId1 = UUID.fromString(objectMapper.readValue(res1.getResponse().getContentAsString(), Map.class).get("id").toString());
        UUID fileId2 = UUID.fromString(objectMapper.readValue(res2.getResponse().getContentAsString(), Map.class).get("id").toString());

        StoredFile stored1 = storedFileRepository.findById(fileId1).orElseThrow();
        StoredFile stored2 = storedFileRepository.findById(fileId2).orElseThrow();

        assertThat(stored1.getEncryptionIv()).isNotEqualTo(stored2.getEncryptionIv());
        assertThat(stored1.getStorageKey()).isNotEqualTo(stored2.getStorageKey());
    }

    @Test
    @DisplayName("Upload magic-byte validation rejects disguised exe or text files")
    void shouldRejectDisguisedFilesByMagicBytes() throws Exception {
        String token = getAuthToken("patient_magic@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        // Fake jpeg that has MZ (executable) header
        byte[] fakeExe = new byte[]{'M', 'Z', 0x00, 0x00, 0x00};
        MockMultipartFile disguisedExe = new MockMultipartFile(
                "file", "virus.jpg", "image/jpeg", fakeExe);

        mockMvc.perform(multipart("/api/v1/files")
                        .file(disguisedExe)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Only JPEG, PNG, and PDF")));

        // Plain text disguised as pdf
        MockMultipartFile textAsPdf = new MockMultipartFile(
                "file", "notes.pdf", "application/pdf", "Hello world text".getBytes());

        mockMvc.perform(multipart("/api/v1/files")
                        .file(textAsPdf)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Purpose by role enforcement rejects unpermitted purpose")
    void shouldEnforcePurposeByRole() throws Exception {
        String patientToken = getAuthToken("patient_purp@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        // PATIENT uploading PHARMACY_LICENSE must be rejected
        MockMultipartFile file = new MockMultipartFile("file", "doc.pdf", "application/pdf", VALID_PDF);
        mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PHARMACY_LICENSE")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("not allowed for role")));
    }

    @Test
    @DisplayName("Unauthenticated download request returns 401 Unauthorized")
    void shouldReturn401WhenUnauthenticatedUserAttemptsDownload() throws Exception {
        String patientToken = getAuthToken("p_unauth_dl@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        MockMultipartFile file = new MockMultipartFile("file", "test.png", "image/png", VALID_PNG);
        MvcResult upResult = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isCreated())
                .andReturn();
        String fileId = objectMapper.readValue(upResult.getResponse().getContentAsString(), Map.class).get("id").toString();

        mockMvc.perform(get("/api/v1/files/" + fileId))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Another patient attempting to download file gets 404 (not 403)")
    void shouldReturn404WhenAnotherPatientAttemptsDownload() throws Exception {
        String ownerToken = getAuthToken("p_owner_404@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        String otherPatientToken = getAuthToken("p_other_404@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        MockMultipartFile file = new MockMultipartFile("file", "test.png", "image/png", VALID_PNG);
        MvcResult upResult = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isCreated())
                .andReturn();
        String fileId = objectMapper.readValue(upResult.getResponse().getContentAsString(), Map.class).get("id").toString();

        mockMvc.perform(get("/api/v1/files/" + fileId)
                        .header("Authorization", "Bearer " + otherPatientToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("A donor attempting to download a patient file gets 404 (not 403)")
    void shouldReturn404WhenDonorAttemptsDownloadOfPatientFile() throws Exception {
        String ownerToken = getAuthToken("p_owner_donor404@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        String donorToken = getAuthToken("donor_attempt_404@capsule.lk", "StrongPass123!", UserRole.DONOR);

        MockMultipartFile file = new MockMultipartFile("file", "test.png", "image/png", VALID_PNG);
        MvcResult upResult = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isCreated())
                .andReturn();
        String fileId = objectMapper.readValue(upResult.getResponse().getContentAsString(), Map.class).get("id").toString();

        mockMvc.perform(get("/api/v1/files/" + fileId)
                        .header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Owner can download file with required Cache-Control, X-Content-Type-Options, and Content-Disposition headers")
    void shouldAllowOwnerToDownloadWithRequiredSecurityHeaders() throws Exception {
        String ownerToken = getAuthToken("p_owner_download@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        MockMultipartFile file = new MockMultipartFile("file", "my_prescription.png", "image/png", VALID_PNG);
        MvcResult upResult = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isCreated())
                .andReturn();
        String fileId = objectMapper.readValue(upResult.getResponse().getContentAsString(), Map.class).get("id").toString();

        mockMvc.perform(get("/api/v1/files/" + fileId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("inline; filename=")))
                .andExpect(content().bytes(VALID_PNG));
    }

    @Test
    @DisplayName("Admin can download user file and an immutable audit_logs row is written")
    void shouldAllowAdminToDownloadAndRecordAudit() throws Exception {
        String ownerToken = getAuthToken("p_admin_audit@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        LoginRequest adminLogin = LoginRequest.builder().email("system_admin@capsule.lk").password("AdminSecurePass2026!").build();
        MvcResult adminRes = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(adminLogin))).andReturn();
        String adminToken = objectMapper.readValue(adminRes.getResponse().getContentAsString(), AuthResponse.class).getAccessToken();

        MockMultipartFile file = new MockMultipartFile("file", "audit_test.png", "image/png", VALID_PNG);
        MvcResult upResult = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isCreated())
                .andReturn();
        String fileId = objectMapper.readValue(upResult.getResponse().getContentAsString(), Map.class).get("id").toString();

        int initialAuditCount = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("stored_files", UUID.fromString(fileId)).size();

        mockMvc.perform(get("/api/v1/files/" + fileId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(VALID_PNG));

        int newAuditCount = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("stored_files", UUID.fromString(fileId)).size();
        assertThat(newAuditCount).isEqualTo(initialAuditCount + 1);
    }

    @Test
    @DisplayName("An assigned DOCTOR with a PENDING confirmation can download that prescription's files")
    void shouldAllowAssignedDoctorWithPendingConfirmationToDownloadPrescriptionFile() throws Exception {
        String patientToken = getAuthToken("patient_doc_dl@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        User patient = userRepository.findByEmail("patient_doc_dl@capsule.lk").orElseThrow();

        // 1. Patient uploads prescription file
        MockMultipartFile file = new MockMultipartFile("file", "rx_doc.pdf", "application/pdf", VALID_PDF);
        MvcResult upResult = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isCreated())
                .andReturn();
        UUID fileId = UUID.fromString(objectMapper.readValue(upResult.getResponse().getContentAsString(), Map.class).get("id").toString());

        // 2. Setup prescription and pending confirmation for doctor
        String doctorToken = getAuthToken("dr_assigned_dl@capsule.lk", "StrongPass123!", UserRole.DOCTOR);
        User doctor = userRepository.findByEmail("dr_assigned_dl@capsule.lk").orElseThrow();
        User admin = userRepository.findByEmail("system_admin@capsule.lk").orElseThrow();

        UUID prescId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO prescriptions (id, patient_id, status, issued_date, valid_until) VALUES (?, ?, 'PENDING', CURRENT_DATE, CURRENT_DATE + 30)", prescId, patient.getId());
        jdbcTemplate.update("INSERT INTO prescription_files (id, prescription_id, file_id) VALUES (?, ?, ?)", UUID.randomUUID(), prescId, fileId);
        jdbcTemplate.update("INSERT INTO doctor_confirmations (id, target_type, target_id, requested_by, doctor_id, status) VALUES (?, 'PRESCRIPTION', ?, ?, ?, 'PENDING')",
                UUID.randomUUID(), prescId, admin.getId(), doctor.getId());

        // 3. Assigned doctor downloads prescription file -> 200 OK
        mockMvc.perform(get("/api/v1/files/" + fileId)
                        .header("Authorization", "Bearer " + doctorToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(VALID_PDF));
    }

    @Test
    @DisplayName("An assigned DOCTOR cannot download non-prescription files (e.g. NIC) and receives 404")
    void shouldRejectAssignedDoctorFromDownloadingNicFileWith404() throws Exception {
        String patientToken = getAuthToken("patient_doc_nic@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        User patient = userRepository.findByEmail("patient_doc_nic@capsule.lk").orElseThrow();

        // 1. Patient uploads NIC file
        MockMultipartFile nicFile = new MockMultipartFile("file", "nic.png", "image/png", VALID_PNG);
        MvcResult nicUp = mockMvc.perform(multipart("/api/v1/files")
                        .file(nicFile)
                        .param("purpose", "NIC")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isCreated())
                .andReturn();
        UUID nicFileId = UUID.fromString(objectMapper.readValue(nicUp.getResponse().getContentAsString(), Map.class).get("id").toString());

        // 2. Setup prescription with doctor confirmation
        String doctorToken = getAuthToken("dr_assigned_nic@capsule.lk", "StrongPass123!", UserRole.DOCTOR);
        User doctor = userRepository.findByEmail("dr_assigned_nic@capsule.lk").orElseThrow();
        User admin = userRepository.findByEmail("system_admin@capsule.lk").orElseThrow();

        UUID prescId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO prescriptions (id, patient_id, status, issued_date, valid_until) VALUES (?, ?, 'PENDING', CURRENT_DATE, CURRENT_DATE + 30)", prescId, patient.getId());
        jdbcTemplate.update("INSERT INTO doctor_confirmations (id, target_type, target_id, requested_by, doctor_id, status) VALUES (?, 'PRESCRIPTION', ?, ?, ?, 'PENDING')",
                UUID.randomUUID(), prescId, admin.getId(), doctor.getId());

        // 3. Assigned doctor attempts to download NIC file -> 404
        mockMvc.perform(get("/api/v1/files/" + nicFileId)
                        .header("Authorization", "Bearer " + doctorToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("An unassigned DOCTOR receives 404 when attempting to download prescription files")
    void shouldRejectUnassignedDoctorFromDownloadingPrescriptionFileWith404() throws Exception {
        String patientToken = getAuthToken("patient_unassigned_dl@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        MockMultipartFile file = new MockMultipartFile("file", "rx_unassigned.pdf", "application/pdf", VALID_PDF);
        MvcResult upResult = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isCreated())
                .andReturn();
        UUID fileId = UUID.fromString(objectMapper.readValue(upResult.getResponse().getContentAsString(), Map.class).get("id").toString());

        String otherDoctorToken = getAuthToken("dr_other_unassigned@capsule.lk", "StrongPass123!", UserRole.DOCTOR);

        mockMvc.perform(get("/api/v1/files/" + fileId)
                        .header("Authorization", "Bearer " + otherDoctorToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Users can list their own files via GET /api/v1/files/mine with optional purpose filter")
    void shouldAllowUserToListTheirOwnFilesWithOptionalPurposeFilter() throws Exception {
        String patientToken = getAuthToken("patient_mine_list@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        MockMultipartFile f1 = new MockMultipartFile("file", "nic.png", "image/png", VALID_PNG);
        mockMvc.perform(multipart("/api/v1/files").file(f1).param("purpose", "NIC").header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isCreated());

        MockMultipartFile f2 = new MockMultipartFile("file", "rx.pdf", "application/pdf", VALID_PDF);
        mockMvc.perform(multipart("/api/v1/files").file(f2).param("purpose", "PRESCRIPTION").header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isCreated());

        // All mine
        mockMvc.perform(get("/api/v1/files/mine")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(2));

        // Filtered by purpose=NIC
        mockMvc.perform(get("/api/v1/files/mine?purpose=NIC")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].purpose").value("NIC"));
    }
}
