package com.capsule.security;

import com.capsule.domain.*;
import com.capsule.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CrossUserAccessIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private DeviceTokenRepository deviceTokenRepository;

    @Autowired
    private DoctorConfirmationRepository doctorConfirmationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private User patient1;
    private User patient2;
    private User donor1;
    private User donor2;
    private User doctor1;
    private User doctor2;

    private String patient1Token;
    private String patient2Token;
    private String donor1Token;
    private String donor2Token;
    private String doctor1Token;
    private String doctor2Token;

    @BeforeEach
    void setUp() {
        patient1 = getOrCreateUser("idor-patient1@capsule.lk", UserRole.PATIENT);
        patient2 = getOrCreateUser("idor-patient2@capsule.lk", UserRole.PATIENT);
        donor1 = getOrCreateUser("idor-donor1@capsule.lk", UserRole.DONOR);
        donor2 = getOrCreateUser("idor-donor2@capsule.lk", UserRole.DONOR);
        doctor1 = getOrCreateUser("idor-doctor1@capsule.lk", UserRole.DOCTOR);
        doctor2 = getOrCreateUser("idor-doctor2@capsule.lk", UserRole.DOCTOR);

        patient1Token = "Bearer " + jwtService.generateAccessToken(patient1);
        patient2Token = "Bearer " + jwtService.generateAccessToken(patient2);
        donor1Token = "Bearer " + jwtService.generateAccessToken(donor1);
        donor2Token = "Bearer " + jwtService.generateAccessToken(donor2);
        doctor1Token = "Bearer " + jwtService.generateAccessToken(doctor1);
        doctor2Token = "Bearer " + jwtService.generateAccessToken(doctor2);
    }

    private User getOrCreateUser(String email, UserRole role) {
        return userRepository.findByEmail(email).orElseGet(() -> userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode("Password123!"))
                .fullName("User " + email)
                .role(role)
                .verificationStatus(VerificationStatus.APPROVED)
                .isBlocked(false)
                .phone("+94770000000")
                .build()));
    }

    @Test
    @DisplayName("Non-existent or other patient's prescription returns 404")
    void shouldReturn404ForCrossUserPrescriptionAccess() throws Exception {
        mockMvc.perform(get("/api/v1/patient/prescriptions/" + UUID.randomUUID())
                        .header("Authorization", patient2Token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Non-existent or other donor's listing returns 404")
    void shouldReturn404ForCrossUserListingAccess() throws Exception {
        UUID fakeId = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/donor/listings/" + fakeId)
                        .header("Authorization", donor2Token))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/v1/donor/listings/" + fakeId)
                        .header("Authorization", donor2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantityTotal\": 5}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/donor/listings/" + fakeId + "/withdraw")
                        .header("Authorization", donor2Token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Non-existent or other patient's claim returns 404")
    void shouldReturn404ForCrossUserPatientClaimAccess() throws Exception {
        UUID fakeId = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/patient/claims/" + fakeId)
                        .header("Authorization", patient2Token))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/patient/claims/" + fakeId + "/cancel")
                        .header("Authorization", patient2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\": \"cancelled\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Non-existent or other donor's claim returns 404")
    void shouldReturn404ForCrossUserDonorClaimAccess() throws Exception {
        mockMvc.perform(get("/api/v1/donor/claims/" + UUID.randomUUID())
                        .header("Authorization", donor2Token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Non-existent or other user's file returns 404")
    void shouldReturn404ForCrossUserFileAccess() throws Exception {
        mockMvc.perform(get("/api/v1/files/" + UUID.randomUUID())
                        .header("Authorization", patient2Token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Other user cannot mark notification as read (returns 404)")
    void shouldReturn404WhenMarkingAnotherUsersNotificationAsRead() throws Exception {
        Notification notification = notificationRepository.save(Notification.builder()
                .userId(patient1.getId())
                .title("Secret Note")
                .message("Private message for patient 1")
                .type("GENERAL")
                .build());

        mockMvc.perform(post("/api/v1/notifications/" + notification.getId() + "/read")
                        .header("Authorization", patient2Token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Other user cannot delete device token (returns 404)")
    void shouldReturn404WhenDeletingAnotherUsersDeviceToken() throws Exception {
        DeviceToken token = deviceTokenRepository.save(DeviceToken.builder()
                .userId(patient1.getId())
                .token("fcm-token-" + UUID.randomUUID())
                .platform("ANDROID")
                .build());

        mockMvc.perform(delete("/api/v1/devices/" + token.getId())
                        .header("Authorization", patient2Token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Other doctor cannot confirm or reject doctor confirmation (returns 404)")
    void shouldReturn404WhenAnotherDoctorActsOnConfirmation() throws Exception {
        DoctorConfirmation confirmation = doctorConfirmationRepository.save(DoctorConfirmation.builder()
                .requestedBy(patient1)
                .doctor(doctor1)
                .targetType(DoctorConfirmationTargetType.PRESCRIPTION)
                .targetId(UUID.randomUUID())
                .status(DoctorConfirmationStatus.PENDING)
                .build());

        mockMvc.perform(post("/api/v1/doctor/confirmations/" + confirmation.getId() + "/confirm")
                        .header("Authorization", doctor2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\": \"Approved by wrong doctor\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/doctor/confirmations/" + confirmation.getId() + "/reject")
                        .header("Authorization", doctor2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\": \"Rejected by wrong doctor\"}"))
                .andExpect(status().isNotFound());
    }
}
