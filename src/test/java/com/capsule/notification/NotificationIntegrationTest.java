package com.capsule.notification;

import com.capsule.domain.DonorType;
import com.capsule.domain.Notification;
import com.capsule.domain.User;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import com.capsule.dto.NotificationResponse;
import com.capsule.dto.PageResponse;
import com.capsule.dto.RegisterDeviceTokenRequest;
import com.capsule.repository.DeviceTokenRepository;
import com.capsule.repository.NotificationRepository;
import com.capsule.repository.UserRepository;
import com.capsule.security.JwtService;
import com.capsule.security.UserPrincipal;
import com.capsule.service.FcmPushSender;
import com.capsule.service.NotificationService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class NotificationIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_notification_test")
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
        registry.add("capsule.storage.path", () -> "./target/test-storage-notification");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private DeviceTokenRepository deviceTokenRepository;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @SpyBean
    private FcmPushSender fcmPushSender;

    private User user1;
    private User user2;

    @BeforeEach
    void setUp() {
        reset(fcmPushSender);
        deviceTokenRepository.deleteAll();
        notificationRepository.deleteAll();

        String id1 = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String id2 = UUID.randomUUID().toString().replace("-", "").substring(0, 8);

        user1 = userRepository.save(User.builder()
                .email("notif_user1_" + id1 + "@test.lk")
                .passwordHash(passwordEncoder.encode("Pass123!"))
                .fullName("User One")
                .phone("077" + id1.substring(0, 7))
                .nicNumber("199" + id1)
                .role(UserRole.PATIENT)
                .verificationStatus(VerificationStatus.APPROVED)
                .district("Colombo")
                .publicAlias("PT-" + id1.toUpperCase())
                .build());

        user2 = userRepository.save(User.builder()
                .email("notif_user2_" + id2 + "@test.lk")
                .passwordHash(passwordEncoder.encode("Pass123!"))
                .fullName("User Two")
                .phone("077" + id2.substring(0, 7))
                .nicNumber("199" + id2)
                .role(UserRole.DONOR)
                .donorType(DonorType.INDIVIDUAL)
                .verificationStatus(VerificationStatus.APPROVED)
                .district("Kandy")
                .publicAlias("DN-" + id2.toUpperCase())
                .build());
    }

    private String getAuthToken(User user) {
        return jwtService.generateAccessToken(user);
    }

    @Test
    @DisplayName("Notifications: owner-only access; non-owner gets 404")
    void testOwnerOnlyAccessNonOwnerGets404() throws Exception {
        Notification n1 = notificationService.create(
                user1.getId(), "CLAIM_APPROVED", "Claim Approved", "Your claim was approved", UUID.randomUUID());

        String token2 = getAuthToken(user2);

        // User2 attempts to mark User1's notification as read -> 404
        mockMvc.perform(post("/api/v1/notifications/{id}/read", n1.getId())
                        .header("Authorization", "Bearer " + token2))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Notifications: read and unread-count operations")
    void testReadAndUnreadCountOperations() throws Exception {
        String token1 = getAuthToken(user1);

        notificationService.create(user1.getId(), "TYPE_A", "Title A", "Message A", null);
        Notification n2 = notificationService.create(user1.getId(), "TYPE_B", "Title B", "Message B", null);

        // Check unread count = 2
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + token1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2));

        // Mark n2 as read
        mockMvc.perform(post("/api/v1/notifications/{id}/read", n2.getId())
                        .header("Authorization", "Bearer " + token1))
                .andExpect(status().isOk());

        // Check unread count = 1
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + token1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));

        // Mark all as read
        mockMvc.perform(post("/api/v1/notifications/read-all")
                        .header("Authorization", "Bearer " + token1))
                .andExpect(status().isNoContent());

        // Check unread count = 0
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + token1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));
    }

    @Test
    @DisplayName("Device tokens: upsert and delete (owner only)")
    void testDeviceTokenUpsertAndDelete() throws Exception {
        String token1 = getAuthToken(user1);
        String token2 = getAuthToken(user2);

        RegisterDeviceTokenRequest regReq = RegisterDeviceTokenRequest.builder()
                .token("fcm-test-token-12345")
                .platform("ANDROID")
                .build();

        // 1. Register device token
        mockMvc.perform(post("/api/v1/devices")
                        .header("Authorization", "Bearer " + token1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isCreated());

        var tokens = deviceTokenRepository.findByUserId(user1.getId());
        assertThat(tokens).hasSize(1);
        UUID deviceTokenId = tokens.get(0).getId();

        // 2. Upsert same token with new platform -> updates existing row
        RegisterDeviceTokenRequest updateReq = RegisterDeviceTokenRequest.builder()
                .token("fcm-test-token-12345")
                .platform("IOS")
                .build();

        mockMvc.perform(post("/api/v1/devices")
                        .header("Authorization", "Bearer " + token1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isCreated());

        tokens = deviceTokenRepository.findByUserId(user1.getId());
        assertThat(tokens).hasSize(1);
        assertThat(tokens.get(0).getPlatform()).isEqualTo("IOS");

        // 3. User2 tries to delete User1's token -> 404
        mockMvc.perform(delete("/api/v1/devices/{id}", deviceTokenId)
                        .header("Authorization", "Bearer " + token2))
                .andExpect(status().isNotFound());

        // 4. User1 deletes own token -> 204
        mockMvc.perform(delete("/api/v1/devices/{id}", deviceTokenId)
                        .header("Authorization", "Bearer " + token1))
                .andExpect(status().isNoContent());

        assertThat(deviceTokenRepository.findById(deviceTokenId)).isEmpty();
    }

    @Test
    @DisplayName("Transactional event: failing push sender does NOT roll back notification creation")
    void testFailingPushSenderDoesNotRollback() {
        doThrow(new RuntimeException("Simulated FCM outage"))
                .when(fcmPushSender).sendPush(any(), any());

        // Creating a notification should still succeed and commit to database
        Notification created = notificationService.create(
                user1.getId(), "TEST_EVENT", "Test Event", "Test body", UUID.randomUUID());

        assertThat(created).isNotNull();
        assertThat(notificationRepository.findById(created.getId())).isPresent();
    }
}
