package com.capsule.security;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.capsule.domain.*;
import com.capsule.dto.AuthResponse;
import com.capsule.dto.CreateReportRequest;
import com.capsule.dto.RefreshTokenRequest;
import com.capsule.dto.RegisterRequest;
import com.capsule.repository.ListingRepository;
import com.capsule.repository.MedicineCatalogRepository;
import com.capsule.repository.UserRepository;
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

    private ListAppender<ILoggingEvent> logWatcher;
    private Logger rootLogger;
    private Logger capsuleLogger;
    private Logger securityLogger;
    private Logger hibernateLogger;
    private Level origCapsuleLevel;
    private Level origSecurityLevel;
    private Level origHibernateLevel;

    @BeforeEach
    void setUp() {
        rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        logWatcher = new ListAppender<>();
        logWatcher.start();
        rootLogger.addAppender(logWatcher);

        capsuleLogger = (Logger) LoggerFactory.getLogger("com.capsule");
        securityLogger = (Logger) LoggerFactory.getLogger("org.springframework.security");
        hibernateLogger = (Logger) LoggerFactory.getLogger("org.hibernate");

        origCapsuleLevel = capsuleLogger.getLevel();
        origSecurityLevel = securityLogger.getLevel();
        origHibernateLevel = hibernateLogger.getLevel();
    }

    @AfterEach
    void tearDown() {
        resetDebugLoggers();
        if (rootLogger != null && logWatcher != null) {
            rootLogger.detachAppender(logWatcher);
            logWatcher.stop();
        }
    }

    private void enableDebugLoggers() {
        if (capsuleLogger != null) capsuleLogger.setLevel(Level.DEBUG);
        if (securityLogger != null) securityLogger.setLevel(Level.DEBUG);
        if (hibernateLogger != null) {
            hibernateLogger.setLevel(Level.DEBUG);
            ((Logger) LoggerFactory.getLogger("org.hibernate.event")).setLevel(Level.WARN);
        }
    }

    private void resetDebugLoggers() {
        if (capsuleLogger != null) capsuleLogger.setLevel(origCapsuleLevel);
        if (securityLogger != null) securityLogger.setLevel(origSecurityLevel);
        if (hibernateLogger != null) {
            hibernateLogger.setLevel(origHibernateLevel);
            ((Logger) LoggerFactory.getLogger("org.hibernate.event")).setLevel(origHibernateLevel);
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
                .role(UserRole.PATIENT)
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

    @Test
    @DisplayName("Duplicate-email registration at DEBUG level logs zero test email, password, NIC or phone")
    void shouldSanitizeLogsOnDuplicateEmailRegistration() throws Exception {
        String testEmail = "dup-reg-" + UUID.randomUUID() + "@capsule.lk";
        String testPassword = "SuperSecretPassword123!";
        String testNic = "199312345678";
        String testPhone = "+94771234567";

        RegisterRequest req = RegisterRequest.builder()
                .email(testEmail)
                .password(testPassword)
                .fullName("Original User")
                .role(UserRole.PATIENT)
                .nicNumber(testNic)
                .phone(testPhone)
                .district("Colombo")
                .build();

        // 1st registration
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        enableDebugLoggers();
        logWatcher.list.clear();
        try {
            // 2nd duplicate registration -> 409 Conflict
            mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isConflict());

            List<String> logMessages = logWatcher.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .toList();

            for (String msg : logMessages) {
                assertThat(msg).as("Log should not contain duplicate email").doesNotContain(testEmail);
                assertThat(msg).as("Log should not contain password").doesNotContain(testPassword);
                assertThat(msg).as("Log should not contain NIC").doesNotContain(testNic);
                assertThat(msg).as("Log should not contain phone").doesNotContain(testPhone);
            }
        } finally {
            resetDebugLoggers();
        }
    }

    @Test
    @DisplayName("Login with unknown email at DEBUG level logs zero email, password or credentials")
    void shouldSanitizeLogsOnUnknownEmailLogin() throws Exception {
        enableDebugLoggers();
        logWatcher.list.clear();
        try {
            String unknownEmail = "unknown-user-" + UUID.randomUUID() + "@capsule.lk";
            String unknownPassword = "WrongPassword999!Sensitive";

            String loginPayload = String.format("{\"email\":\"%s\",\"password\":\"%s\"}", unknownEmail, unknownPassword);
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginPayload))
                    .andExpect(status().isUnauthorized());

            List<String> logMessages = logWatcher.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .toList();

            for (String msg : logMessages) {
                assertThat(msg).as("Log should not contain unknown email").doesNotContain(unknownEmail);
                assertThat(msg).as("Log should not contain password").doesNotContain(unknownPassword);
            }
        } finally {
            resetDebugLoggers();
        }
    }

    @Test
    @DisplayName("Malformed and expired JWT at DEBUG level logs zero token contents")
    void shouldSanitizeLogsOnMalformedAndExpiredJwt() throws Exception {
        enableDebugLoggers();
        logWatcher.list.clear();
        try {
            String malformedToken = "eyJhbGciOiJIUzI1NiJ9.malformedtokenpayload12345.signatureInvalid";

            mockMvc.perform(get("/api/v1/auth/me")
                            .header("Authorization", "Bearer " + malformedToken))
                    .andExpect(status().isUnauthorized());

            List<String> malformedLogs = logWatcher.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .toList();

            for (String msg : malformedLogs) {
                assertThat(msg).as("Log should not contain malformed token").doesNotContain(malformedToken);
            }

            // Expired token test
            logWatcher.list.clear();
            String expiredToken = io.jsonwebtoken.Jwts.builder()
                    .subject(UUID.randomUUID().toString())
                    .claim("role", "PATIENT")
                    .issuedAt(new java.util.Date(System.currentTimeMillis() - 120_000))
                    .expiration(new java.util.Date(System.currentTimeMillis() - 60_000))
                    .signWith(io.jsonwebtoken.security.Keys.hmacShaKeyFor("a-very-long-unique-production-secret-key-32-chars!!".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                    .compact();

            mockMvc.perform(get("/api/v1/auth/me")
                            .header("Authorization", "Bearer " + expiredToken))
                    .andExpect(status().isUnauthorized());

            List<String> expiredLogs = logWatcher.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .toList();

            for (String msg : expiredLogs) {
                assertThat(msg).as("Log should not contain expired token").doesNotContain(expiredToken);
            }
        } finally {
            resetDebugLoggers();
        }
    }

    @Test
    @DisplayName("Disguised-file upload rejection at DEBUG level logs zero client filename or file content")
    void shouldSanitizeLogsOnDisguisedFileUploadRejection() throws Exception {
        // Authenticate a user
        User user = userRepository.save(User.builder()
                .email("file-tester-" + UUID.randomUUID() + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("TestPass123!"))
                .fullName("File Tester")
                .role(UserRole.PATIENT)
                .nicNumber("1994" + (int)(Math.random() * 89999999 + 10000000))
                .phone("+9477" + (int)(Math.random() * 8999999 + 1000000))
                .district("Gampaha")
                .verificationStatus(VerificationStatus.APPROVED)
                .build());

        String token = jwtService.generateAccessToken(user);

        enableDebugLoggers();
        logWatcher.list.clear();
        try {
            String sensitiveFilename = "confidential_medical_record_disguised.png";
            byte[] fakeContent = "MZ-EXECUTABLE-DISGUISED-AS-PNG-FILE-CONTENT".getBytes();

            MockMultipartFile file = new MockMultipartFile("file", sensitiveFilename, "image/png", fakeContent);
            mockMvc.perform(multipart("/api/v1/files")
                            .file(file)
                            .param("purpose", "PRESCRIPTION")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isBadRequest());

            List<String> logMessages = logWatcher.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .toList();

            for (String msg : logMessages) {
                assertThat(msg).as("Log should not contain sensitive client filename").doesNotContain(sensitiveFilename);
                assertThat(msg).as("Log should not contain disguised file content").doesNotContain("MZ-EXECUTABLE");
            }
        } finally {
            resetDebugLoggers();
        }
    }

    @Test
    @DisplayName("User report creation at DEBUG level logs zero free-text description")
    void shouldSanitizeLogsOnUserReportWithFreeTextDescription() throws Exception {
        User reporter = userRepository.save(User.builder()
                .email("reporter-" + UUID.randomUUID() + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("TestPass123!"))
                .fullName("Reporter User")
                .role(UserRole.PATIENT)
                .nicNumber("1995" + (int)(Math.random() * 89999999 + 10000000))
                .phone("+9477" + (int)(Math.random() * 8999999 + 1000000))
                .district("Colombo")
                .verificationStatus(VerificationStatus.APPROVED)
                .build());

        User donor = userRepository.save(User.builder()
                .email("donor-" + UUID.randomUUID() + "@capsule.lk")
                .passwordHash(passwordEncoder.encode("TestPass123!"))
                .fullName("Donor User")
                .role(UserRole.DONOR)
                .donorType(DonorType.INDIVIDUAL)
                .nicNumber("1996" + (int)(Math.random() * 89999999 + 10000000))
                .phone("+9477" + (int)(Math.random() * 8999999 + 1000000))
                .district("Kandy")
                .verificationStatus(VerificationStatus.APPROVED)
                .build());

        MedicineCatalog catalog = catalogRepository.findByCode("CVD-04").orElseThrow();

        Listing listing = listingRepository.save(Listing.builder()
                .donor(donor)
                .catalog(catalog)
                .dosageForm(DosageForm.TABLET)
                .strengthValue(new BigDecimal("10"))
                .strengthUnit("MG")
                .quantityUnit(QuantityUnit.TABLET)
                .quantityTotal(30)
                .quantityReserved(0)
                .quantityHandedOver(0)
                .expiryDate(LocalDate.now().plusMonths(9))
                .status(ListingStatus.APPROVED)
                .listingType(ListingType.DONATE)
                .build());

        String token = jwtService.generateAccessToken(reporter);
        String sensitiveFreeText = "ConfidentialSuspiciousDescriptionDetails98765XYZ!";

        CreateReportRequest request = CreateReportRequest.builder()
                .reportType(ReportType.SUSPICIOUS_LISTING)
                .listingId(listing.getId())
                .description(sensitiveFreeText)
                .build();

        enableDebugLoggers();
        logWatcher.list.clear();
        try {
            mockMvc.perform(post("/api/v1/reports")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isCreated());

            List<String> logMessages = logWatcher.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .toList();

            for (String msg : logMessages) {
                assertThat(msg).as("Log should not contain sensitive free-text description").doesNotContain(sensitiveFreeText);
            }
        } finally {
            resetDebugLoggers();
        }
    }
}
