package com.capsule.security;

import com.capsule.domain.FilePurpose;
import com.capsule.domain.StoredFile;
import com.capsule.domain.User;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import com.capsule.repository.StoredFileRepository;
import com.capsule.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = {
        "capsule.storage.max-uploads-per-hour=3",
        "capsule.storage.user-quota-mb=1"
})
class FileUploadLimitsIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    private static final byte[] VALID_PNG = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StoredFileRepository storedFileRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private User patient;
    private String token;

    @BeforeEach
    void setUp() {
        patient = userRepository.findByEmail("upload-limit@capsule.lk").orElseGet(() -> userRepository.save(User.builder()
                .email("upload-limit@capsule.lk")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .fullName("Upload Limit Tester")
                .role(UserRole.PATIENT)
                .verificationStatus(VerificationStatus.APPROVED)
                .isBlocked(false)
                .phone("+94770000001")
                .build()));
        token = "Bearer " + jwtService.generateAccessToken(patient);
    }

    @Test
    @DisplayName("Hourly upload limit returns 429 when exceeded")
    void shouldReturn429WhenHourlyUploadLimitExceeded() throws Exception {
        // Upload 3 valid files (max allowed is 3)
        for (int i = 0; i < 3; i++) {
            MockMultipartFile file = new MockMultipartFile("file", "test" + i + ".png", "image/png", VALID_PNG);
            mockMvc.perform(multipart("/api/v1/files")
                            .file(file)
                            .param("purpose", "PRESCRIPTION")
                            .header("Authorization", token))
                    .andExpect(status().isCreated());
        }

        // 4th upload should be rejected with 429
        MockMultipartFile file4 = new MockMultipartFile("file", "test4.png", "image/png", VALID_PNG);
        mockMvc.perform(multipart("/api/v1/files")
                        .file(file4)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", token))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message", containsString("hourly limit")));
    }

    @Test
    @DisplayName("User storage quota limit returns 413 when exceeded")
    void shouldReturn413WhenUserStorageQuotaExceeded() throws Exception {
        User quotaUser = userRepository.save(User.builder()
                .email("quota-limit-" + UUID.randomUUID() + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .fullName("Quota User")
                .role(UserRole.PATIENT)
                .verificationStatus(VerificationStatus.APPROVED)
                .isBlocked(false)
                .phone("+94770000002")
                .build());
        String quotaToken = "Bearer " + jwtService.generateAccessToken(quotaUser);

        // Pre-seed stored file usage in DB to exhaust the 1 MB quota
        storedFileRepository.save(StoredFile.builder()
                .id(UUID.randomUUID())
                .ownerId(quotaUser.getId())
                .originalName("large-seed.png")
                .storageKey("test/large-seed.enc")
                .contentType("image/png")
                .sizeBytes(1024 * 1024L) // 1 MB
                .encryptionIv(new byte[12])
                .purpose(FilePurpose.PRESCRIPTION)
                .build());

        // Attempt new upload -> should be rejected with 413 Payload Too Large
        MockMultipartFile file = new MockMultipartFile("file", "overflow.png", "image/png", VALID_PNG);
        mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", quotaToken))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.message", containsString("storage quota")));
    }
}
