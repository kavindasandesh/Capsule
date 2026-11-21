package com.capsule.security;

import com.capsule.domain.User;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import com.capsule.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Base64;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("prod")
class ProductionProfileRuntimeIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("capsule.security.jwt.secret", () -> "a-very-long-unique-production-secret-key-32-chars!!");
        registry.add("capsule.security.file-encryption-key", () -> Base64.getEncoder().encodeToString(new byte[32]));
        registry.add("capsule.cors.allowed-origins", () -> "https://app.capsule.lk");
        registry.add("capsule.jobs.enabled", () -> "false");
        registry.add("capsule.docs.enabled", () -> "false");
        registry.add("springdoc.api-docs.enabled", () -> "false");
        registry.add("springdoc.swagger-ui.enabled", () -> "false");
        registry.add("admin.email", () -> "admin_prod@capsule.lk");
        registry.add("admin.password", () -> "StrongProductionAdminPass2026!#");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Test
    @DisplayName("Prod profile: /swagger-ui.html and /v3/api-docs return 404 when capsule.docs.enabled is false")
    void shouldReturn404ForDocsInProductionProfileWhenDisabled() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Prod profile: actuator exposes health (200), and all other management endpoints return 404")
    void shouldExposeOnlyHealthActuatorEndpointInProductionProfile() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/actuator/beans"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Prod profile: forced unexpected exception returns generic 500 without stack trace, class name or exception message")
    void shouldReturnGeneric500WithoutStackTraceOrClassNameOrExceptionMessage() throws Exception {
        User user = userRepository.findByEmail("prod_tester@capsule.lk").orElseGet(() -> {
            User newUser = User.builder()
                    .email("prod_tester@capsule.lk")
                    .passwordHash(passwordEncoder.encode("Password123!"))
                    .fullName("Prod Tester")
                    .role(UserRole.PATIENT)
                    .verificationStatus(VerificationStatus.APPROVED)
                    .isBlocked(false)
                    .build();
            return userRepository.save(newUser);
        });
        String token = jwtService.generateAccessToken(user);

        mockMvc.perform(get("/api/v1/test-security/forced-error")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error").value("Internal Server Error"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred. Please contact system support."))
                // Assert no internal exception details or stack traces leak
                .andExpect(jsonPath("$.message", not(containsString("RuntimeException"))))
                .andExpect(jsonPath("$.message", not(containsString("Forced unhandled exception"))))
                .andExpect(jsonPath("$.stackTrace").doesNotExist())
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.exception").doesNotExist());
    }
}
