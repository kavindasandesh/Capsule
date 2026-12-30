package com.capsule.security;

import com.capsule.domain.User;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import com.capsule.repository.UserRepository;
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

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MassAssignmentIntegrationTest {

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
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private String patientToken;
    private String donorToken;

    @BeforeEach
    void setUp() {
        User patient = userRepository.findByEmail("mass-patient@test.com")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("mass-patient@test.com")
                        .passwordHash(passwordEncoder.encode("Password123!"))
                        .fullName("Mass Patient")
                        .role(UserRole.PATIENT)
                        .verificationStatus(VerificationStatus.APPROVED)
                        .isBlocked(false)
                        .phone("+94771112233")
                        .build()));
        patientToken = "Bearer " + jwtService.generateAccessToken(patient);

        User donor = userRepository.findByEmail("mass-donor@test.com")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("mass-donor@test.com")
                        .passwordHash(passwordEncoder.encode("Password123!"))
                        .fullName("Mass Donor")
                        .role(UserRole.DONOR)
                        .verificationStatus(VerificationStatus.APPROVED)
                        .isBlocked(false)
                        .phone("+94772223344")
                        .build()));
        donorToken = "Bearer " + jwtService.generateAccessToken(donor);
    }

    @Test
    @DisplayName("Should reject unknown client-supplied fields on registration with 400")
    void shouldRejectUnknownFieldsOnRegister() throws Exception {
        String payload = """
                {
                    "email": "hacker@test.com",
                    "password": "Password123!",
                    "fullName": "Evil Hacker",
                    "role": "PATIENT",
                    "phone": "+94779998877",
                    "nic": "199512345678",
                    "addressLine1": "Dark Web St",
                    "city": "Colombo",
                    "postalCode": "00100",
                    "verificationStatus": "APPROVED",
                    "isBlocked": false,
                    "adminId": "00000000-0000-0000-0000-000000000001"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Unrecognized field")));
    }

    @Test
    @DisplayName("Should reject privileged fields on profile update with 400")
    void shouldRejectPrivilegedFieldsOnProfileUpdate() throws Exception {
        String payload = """
                {
                    "phone": "+94779990000",
                    "role": "ADMIN",
                    "verificationStatus": "APPROVED",
                    "isBlocked": false
                }
                """;

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .header("Authorization", patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Unrecognized field")));
    }

    @Test
    @DisplayName("Should reject privileged fields on listing create with 400")
    void shouldRejectPrivilegedFieldsOnListingCreate() throws Exception {
        String payload = """
                {
                    "catalogId": "00000000-0000-0000-0000-000000000001",
                    "quantity": 10,
                    "quantityUnit": "TABLET",
                    "expiryDate": "2027-12-31",
                    "status": "APPROVED",
                    "verifiedBy": "00000000-0000-0000-0000-000000000001",
                    "quantityReserved": 100,
                    "publicAlias": "SUPER_DONOR"
                }
                """;

        mockMvc.perform(post("/api/v1/donor/listings")
                        .header("Authorization", donorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Unrecognized field")));
    }

    @Test
    @DisplayName("Should reject privileged fields on listing update with 400")
    void shouldRejectPrivilegedFieldsOnListingUpdate() throws Exception {
        String payload = """
                {
                    "quantity": 20,
                    "status": "APPROVED",
                    "verifiedBy": "00000000-0000-0000-0000-000000000001",
                    "quantityReserved": 0
                }
                """;

        mockMvc.perform(put("/api/v1/donor/listings/" + UUID.randomUUID())
                        .header("Authorization", donorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Unrecognized field")));
    }

    @Test
    @DisplayName("Should reject privileged fields on claim create with 400")
    void shouldRejectPrivilegedFieldsOnClaimCreate() throws Exception {
        String payload = """
                {
                    "listingId": "00000000-0000-0000-0000-000000000001",
                    "prescriptionItemId": "00000000-0000-0000-0000-000000000002",
                    "quantityRequested": 5,
                    "status": "ADMIN_APPROVED",
                    "adminId": "00000000-0000-0000-0000-000000000003"
                }
                """;

        mockMvc.perform(post("/api/v1/patient/claims")
                        .header("Authorization", patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Unrecognized field")));
    }
}
