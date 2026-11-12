package com.capsule.catalog;

import com.capsule.domain.DosageForm;
import com.capsule.domain.MedicineCatalog;
import com.capsule.domain.UserRole;
import com.capsule.dto.*;
import com.capsule.repository.AuditLogRepository;
import com.capsule.repository.MedicineCatalogDosageFormRepository;
import com.capsule.repository.MedicineCatalogRepository;
import com.capsule.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MedicineCatalogIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_catalog_test")
            .withUsername("capsule_catalog_user")
            .withPassword("capsule_catalog_pass");

    private static final String TEST_JWT_SECRET = "capsule-super-secure-jwt-secret-key-32-bytes-long-min!";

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
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MedicineCatalogRepository catalogRepository;

    @Autowired
    private MedicineCatalogDosageFormRepository dosageFormRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    private String getAuthToken(String email, String password, UserRole role) throws Exception {
        if (!userRepository.existsByEmail(email)) {
            RegisterRequest reg = RegisterRequest.builder()
                    .email(email)
                    .password(password)
                    .fullName("User " + role)
                    .role(role)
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
    @DisplayName("Migration verification: exactly 87 rows; handling classes A=32, B=16, C=31, D=8; NMRA status 86 UNKNOWN, 1 NOT_REGISTERED; every row has allowed forms")
    void shouldVerifyCatalogSeedDataCounts() {
        long total = catalogRepository.count();
        assertThat(total).isEqualTo(87);

        assertThat(catalogRepository.countByHandlingClassAndActive("A", true)).isEqualTo(32);
        assertThat(catalogRepository.countByHandlingClassAndActive("B", true)).isEqualTo(16);
        assertThat(catalogRepository.countByHandlingClassAndActive("C", true)).isEqualTo(31);
        assertThat(catalogRepository.countByHandlingClassAndActive("D", true)).isEqualTo(8);

        assertThat(catalogRepository.countActiveByNmraStatus("UNKNOWN")).isEqualTo(86);
        assertThat(catalogRepository.countActiveByNmraStatus("NOT_REGISTERED")).isEqualTo(1);

        // Every row has at least one allowed dosage form
        List<MedicineCatalog> all = catalogRepository.findAll();
        for (MedicineCatalog m : all) {
            assertThat(dosageFormRepository.findByCatalogId(m.getId())).isNotEmpty();
        }
    }

    @Test
    @DisplayName("Search and filters work as expected")
    void shouldSearchAndFilterCatalog() throws Exception {
        String token = getAuthToken("catalog_user@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        // Search by INN/generic name
        mockMvc.perform(get("/api/v1/catalog")
                        .param("q", "trastuzumab")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));

        // Filter by category
        mockMvc.perform(get("/api/v1/catalog")
                        .param("category", "Oncology")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(44));

        // Filter by handling_class
        mockMvc.perform(get("/api/v1/catalog")
                        .param("handlingClass", "D")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(8));

        // Filter by dosage_form
        mockMvc.perform(get("/api/v1/catalog")
                        .param("dosageForm", "TABLET")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isNotEmpty());
    }

    @Test
    @DisplayName("Non-admin cannot mutate catalog; Admin mutations write audit rows")
    void shouldEnforceAdminRoleAndAuditOnCatalogMutations() throws Exception {
        String patientToken = getAuthToken("patient_mut@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        LoginRequest adminLogin = LoginRequest.builder().email("system_admin@capsule.lk").password("AdminSecurePass2026!").build();
        MvcResult adminRes = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(adminLogin))).andReturn();
        String adminToken = objectMapper.readValue(adminRes.getResponse().getContentAsString(), AuthResponse.class).getAccessToken();

        MedicineCatalogRequest newEntry = MedicineCatalogRequest.builder()
                .code("NEW-01")
                .genericName("testgeneric")
                .displayName("Test Generic")
                .category("Cardiovascular")
                .handlingClass("A")
                .nmraStatus("UNKNOWN")
                .isCombination(false)
                .allowedDosageForms(List.of(DosageForm.TABLET))
                .build();

        // 1. Patient attempt to create returns 403
        mockMvc.perform(post("/api/v1/admin/catalog")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + patientToken)
                        .content(objectMapper.writeValueAsString(newEntry)))
                .andExpect(status().isForbidden());

        // 2. Admin creates entry
        MvcResult createRes = mockMvc.perform(post("/api/v1/admin/catalog")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(newEntry)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("NEW-01"))
                .andReturn();

        String entryId = objectMapper.readValue(createRes.getResponse().getContentAsString(), Map.class).get("id").toString();

        // Verify audit log written for create
        assertThat(auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("medicine_catalog", UUID.fromString(entryId)))
                .hasSize(1);

        // 3. Admin updates entry
        newEntry.setDisplayName("Test Generic Updated");
        mockMvc.perform(put("/api/v1/admin/catalog/" + entryId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content(objectMapper.writeValueAsString(newEntry)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Test Generic Updated"));

        // Verify another audit log written for update
        assertThat(auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("medicine_catalog", UUID.fromString(entryId)))
                .hasSize(2);
    }

    @Test
    @DisplayName("Deactivated catalog entries disappear from public search and listing")
    void shouldHideDeactivatedEntriesFromPublicListing() throws Exception {
        String patientToken = getAuthToken("patient_deact@capsule.lk", "StrongPass123!", UserRole.PATIENT);

        LoginRequest adminLogin = LoginRequest.builder().email("system_admin@capsule.lk").password("AdminSecurePass2026!").build();
        MvcResult adminRes = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(adminLogin))).andReturn();
        String adminToken = objectMapper.readValue(adminRes.getResponse().getContentAsString(), AuthResponse.class).getAccessToken();

        MedicineCatalog med = catalogRepository.findByCode("ONC-44").orElseThrow();
        UUID medId = med.getId();

        // 1. Deactivate ONC-44
        mockMvc.perform(patch("/api/v1/admin/catalog/" + medId + "/active")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content("{\"active\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        // 2. Query public search for filgrastim (ONC-44) — should not appear
        mockMvc.perform(get("/api/v1/catalog")
                        .param("q", "filgrastim")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.code == 'ONC-44')]").doesNotExist());

        // 3. Reactivate ONC-44
        mockMvc.perform(patch("/api/v1/admin/catalog/" + medId + "/active")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content("{\"active\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        // 4. Query public search again — should appear
        mockMvc.perform(get("/api/v1/catalog")
                        .param("q", "filgrastim")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.code == 'ONC-44')]").exists());
    }
}
