package com.capsule.file;

import com.capsule.domain.DonorType;
import com.capsule.domain.FilePurpose;
import com.capsule.domain.User;
import com.capsule.domain.UserRole;
import com.capsule.dto.AuthResponse;
import com.capsule.dto.LoginRequest;
import com.capsule.dto.RegisterRequest;
import com.capsule.repository.AuditLogRepository;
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
    private static final String TEST_FILE_KEY = "MTIzNDU2Nzg5MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTI=";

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
    private AuditLogRepository auditLogRepository;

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
                    .build();
            mockMvc.perform(post("/api/v1/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(reg)));
        }
        LoginRequest login = LoginRequest.builder().email(email).password(password).build();
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login))).andReturn();
        return objectMapper.readValue(res.getResponse().getContentAsString(), AuthResponse.class).getAccessToken();
    }

    @Test
    @DisplayName("Upload valid JPEG succeeds, sanitizes path traversal in filename, and returns 201")
    void shouldUploadValidFileSuccessfully() throws Exception {
        String token = getAuthToken("patient_upload@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        MockMultipartFile file = new MockMultipartFile(
                "file", "../../../etc/passwd_prescription.jpg", "image/jpeg", VALID_JPEG);

        MvcResult result = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.purpose").value("PRESCRIPTION"))
                .andExpect(jsonPath("$.originalName").value("passwd_prescription.jpg"))
                .andReturn();

        Map<?, ?> resp = objectMapper.readValue(result.getResponse().getContentAsString(), Map.class);
        assertThat(resp.get("originalName").toString()).doesNotContain("..");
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
    @DisplayName("Access controls: owner and admin can download; others get 404; unauthenticated gets 401; admin download writes audit log")
    void shouldEnforceDownloadAccessControlsAndAudit() throws Exception {
        String patientToken = getAuthToken("owner_p@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        String otherPatientToken = getAuthToken("other_p@capsule.lk", "StrongPass123!", UserRole.PATIENT);
        String donorToken = getAuthToken("donor_p@capsule.lk", "StrongPass123!", UserRole.DONOR);

        // Admin token
        LoginRequest adminLogin = LoginRequest.builder().email("system_admin@capsule.lk").password("AdminSecurePass2026!").build();
        MvcResult adminRes = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(adminLogin))).andReturn();
        String adminToken = objectMapper.readValue(adminRes.getResponse().getContentAsString(), AuthResponse.class).getAccessToken();

        // 1. Owner uploads
        MockMultipartFile file = new MockMultipartFile("file", "my_presc.png", "image/png", VALID_PNG);
        MvcResult upResult = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isCreated())
                .andReturn();
        String fileId = objectMapper.readValue(upResult.getResponse().getContentAsString(), Map.class).get("id").toString();

        // 2. Unauthenticated request gets 401
        mockMvc.perform(get("/api/v1/files/" + fileId))
                .andExpect(status().isUnauthorized());

        // 3. Another patient gets 404 (not 403)
        mockMvc.perform(get("/api/v1/files/" + fileId).header("Authorization", "Bearer " + otherPatientToken))
                .andExpect(status().isNotFound());

        // 4. A donor gets 404
        mockMvc.perform(get("/api/v1/files/" + fileId).header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isNotFound());

        // 5. Owner can download successfully with required headers
        mockMvc.perform(get("/api/v1/files/" + fileId).header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("inline; filename=")))
                .andExpect(content().bytes(VALID_PNG));

        // 6. Admin can download, and an audit_logs row is written
        int initialAuditCount = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("stored_files", UUID.fromString(fileId)).size();

        mockMvc.perform(get("/api/v1/files/" + fileId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(VALID_PNG));

        int newAuditCount = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("stored_files", UUID.fromString(fileId)).size();
        assertThat(newAuditCount).isEqualTo(initialAuditCount + 1);
    }
}
