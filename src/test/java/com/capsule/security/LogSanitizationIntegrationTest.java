package com.capsule.security;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.capsule.dto.AuthResponse;
import com.capsule.dto.RefreshTokenRequest;
import com.capsule.dto.RegisterRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class LogSanitizationIntegrationTest {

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
    private ObjectMapper objectMapper;

    private ListAppender<ILoggingEvent> logWatcher;
    private Logger rootLogger;

    @BeforeEach
    void setUp() {
        rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        logWatcher = new ListAppender<>();
        logWatcher.start();
        rootLogger.addAppender(logWatcher);
    }

    @AfterEach
    void tearDown() {
        if (rootLogger != null && logWatcher != null) {
            rootLogger.detachAppender(logWatcher);
            logWatcher.stop();
        }
    }

    @Test
    @DisplayName("Logs during register, login, refresh, upload, download contain zero PII or raw tokens")
    void shouldSanitizeLogsAcrossAuthenticationAndStorage() throws Exception {
        String testEmail = "pii-sanitized-" + UUID.randomUUID() + "@capsule.lk";
        String testPassword = "SecretPass123!Sensitive";
        String testNic = "199298765432";
        String testPhone = "+94779876543";
        String testDistrict = "Colombo";
        String testFilename = "top_secret_lab_result_image.png";

        // 1. Register
        RegisterRequest registerRequest = RegisterRequest.builder()
                .email(testEmail)
                .password(testPassword)
                .fullName("PII Victim User")
                .role(com.capsule.domain.UserRole.PATIENT)
                .nicNumber(testNic)
                .phone(testPhone)
                .district(testDistrict)
                .build();

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated());

        // 2. Login
        String loginPayload = String.format("{\"email\":\"%s\",\"password\":\"%s\"}", testEmail, testPassword);
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andReturn();

        AuthResponse authResponse = objectMapper.readValue(loginResult.getResponse().getContentAsString(), AuthResponse.class);
        String accessToken = authResponse.getAccessToken();
        String refreshToken = authResponse.getRefreshToken();
        assertThat(accessToken).isNotBlank();
        assertThat(refreshToken).isNotBlank();

        // 3. Refresh token
        RefreshTokenRequest refreshReq = new RefreshTokenRequest(refreshToken);
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isOk());

        // 4. File upload
        MockMultipartFile file = new MockMultipartFile("file", testFilename, "image/png", VALID_PNG);
        MvcResult uploadResult = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .param("purpose", "PRESCRIPTION")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isCreated())
                .andReturn();

        String fileId = objectMapper.readTree(uploadResult.getResponse().getContentAsString()).get("id").asText();

        // 5. File download
        mockMvc.perform(get("/api/v1/files/" + fileId)
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        // Assert all captured log statements
        List<String> logMessages = logWatcher.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .toList();

        for (String msg : logMessages) {
            assertThat(msg).as("Log should not contain raw email").doesNotContain(testEmail);
            assertThat(msg).as("Log should not contain raw password").doesNotContain(testPassword);
            assertThat(msg).as("Log should not contain NIC").doesNotContain(testNic);
            assertThat(msg).as("Log should not contain phone").doesNotContain(testPhone);
            assertThat(msg).as("Log should not contain raw access token").doesNotContain(accessToken);
            assertThat(msg).as("Log should not contain raw refresh token").doesNotContain(refreshToken);
            assertThat(msg).as("Log should not contain client filename").doesNotContain(testFilename);
        }
    }
}
