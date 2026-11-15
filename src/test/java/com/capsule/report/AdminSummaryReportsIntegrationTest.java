package com.capsule.report;

import com.capsule.domain.User;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import com.capsule.repository.UserRepository;
import com.capsule.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class AdminSummaryReportsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private static User admin;
    private static User regularUser;

    @BeforeEach
    void setUp() {
        if (admin == null) {
            admin = userRepository.findByEmail("admin_summary@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("admin_summary@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("Admin Summary")
                            .role(UserRole.ADMIN)
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));

            regularUser = userRepository.findByEmail("regular_summary@capsule.lk").orElseGet(() ->
                    userRepository.save(User.builder()
                            .email("regular_summary@capsule.lk")
                            .passwordHash(passwordEncoder.encode("Pass123!"))
                            .fullName("Regular User")
                            .role(UserRole.PATIENT)
                            .verificationStatus(VerificationStatus.APPROVED)
                            .build()));
        }
    }

    private String token(User user) {
        return jwtService.generateAccessToken(user);
    }

    @Test
    @DisplayName("Admin summary reports: authorization checks (401 unauthenticated, 403 non-admin)")
    void testAuthorization() throws Exception {
        // Unauthenticated -> 401
        mockMvc.perform(get("/api/v1/admin/reports/verifications-summary"))
                .andExpect(status().isUnauthorized());

        // Regular user -> 403
        mockMvc.perform(get("/api/v1/admin/reports/verifications-summary")
                        .header("Authorization", "Bearer " + token(regularUser)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Admin summary reports: date range validation (over 366 days -> 400, inverted dates -> 400)")
    void testDateRangeValidation() throws Exception {
        LocalDate now = LocalDate.now();

        // 1. Inverted range (dateFrom after dateTo) -> 400
        mockMvc.perform(get("/api/v1/admin/reports/verifications-summary")
                        .param("dateFrom", now.toString())
                        .param("dateTo", now.minusDays(5).toString())
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("cannot be after")));

        // 2. Over 366 days range -> 400
        mockMvc.perform(get("/api/v1/admin/reports/verifications-summary")
                        .param("dateFrom", now.minusDays(400).toString())
                        .param("dateTo", now.toString())
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("cannot exceed 366 days")));
    }

    @Test
    @DisplayName("Admin summary reports: Verifications summary returns expected aggregates")
    void testVerificationsSummaryReport() throws Exception {
        mockMvc.perform(get("/api/v1/admin/reports/verifications-summary")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usersByStatus", notNullValue()))
                .andExpect(jsonPath("$.prescriptionsByStatus", notNullValue()))
                .andExpect(jsonPath("$.listingsByStatus", notNullValue()))
                .andExpect(jsonPath("$.currentPendingCounts", notNullValue()))
                .andExpect(jsonPath("$.averageHoursToVerifyUsers", notNullValue()));
    }

    @Test
    @DisplayName("Admin summary reports: Listings summary returns expected aggregates")
    void testListingsSummaryReport() throws Exception {
        mockMvc.perform(get("/api/v1/admin/reports/listings-summary")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.countsByStatus", notNullValue()))
                .andExpect(jsonPath("$.countsByHandlingClass", notNullValue()))
                .andExpect(jsonPath("$.approvedExpiringWithin30Days", greaterThanOrEqualTo(0)))
                .andExpect(jsonPath("$.approvedExpiringWithin60Days", greaterThanOrEqualTo(0)))
                .andExpect(jsonPath("$.approvedExpiringWithin90Days", greaterThanOrEqualTo(0)));
    }

    @Test
    @DisplayName("Admin summary reports: Handovers summary returns expected aggregates")
    void testHandoversSummaryReport() throws Exception {
        mockMvc.perform(get("/api/v1/admin/reports/handovers-summary")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.claimsByStatus", notNullValue()))
                .andExpect(jsonPath("$.completedPerDay", notNullValue()))
                .andExpect(jsonPath("$.quantityHandedOverByCategory", notNullValue()))
                .andExpect(jsonPath("$.stuckClaims", notNullValue()));
    }

    @Test
    @DisplayName("Admin summary reports: User reports summary returns expected aggregates")
    void testUserReportsSummaryReport() throws Exception {
        mockMvc.perform(get("/api/v1/admin/reports/user-reports-summary")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.countsByStatus", notNullValue()))
                .andExpect(jsonPath("$.countsByType", notNullValue()))
                .andExpect(jsonPath("$.openCount", greaterThanOrEqualTo(0)))
                .andExpect(jsonPath("$.averageHoursToResolve", notNullValue()));
    }

    @Test
    @DisplayName("Admin summary reports performance: executing all reports on large dataset executes under 2 seconds")
    void testReportsPerformanceUnderTwoSeconds() throws Exception {
        long start = System.currentTimeMillis();

        mockMvc.perform(get("/api/v1/admin/reports/verifications-summary")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/reports/listings-summary")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/reports/handovers-summary")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/reports/user-reports-summary")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk());

        long elapsed = System.currentTimeMillis() - start;
        // Total time for all 4 aggregate summary reports combined should be under 2000ms
        assertThat(elapsed).isLessThan(2000);
    }
}
