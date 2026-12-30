package com.capsule.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class OpenApiDocsIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("capsule_openapi_test")
            .withUsername("capsule_openapi_user")
            .withPassword("capsule_openapi_pass");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("springdoc.swagger-ui.enabled", () -> "true");
        registry.add("springdoc.api-docs.enabled", () -> "true");
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("OpenAPI /v3/api-docs is publicly reachable and documents auth, user, file, prescription and catalog endpoints")
    void shouldExposeAuthAndUserEndpointsInApiDocs() throws Exception {
        org.springframework.test.web.servlet.MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/auth/register']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/refresh']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/users/me']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/users/me/profile']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/files']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/files/{id}']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/patient/prescriptions']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/patient/prescriptions/{id}']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/catalog']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/catalog/{id}']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/catalog']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/claims']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/reports']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/reports/mine']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/user-reports']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/user-reports/{id}']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/user-reports/{id}/start-review']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/user-reports/{id}/resolve']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/reports/verifications-summary']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/reports/listings-summary']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/reports/handovers-summary']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/reports/user-reports-summary']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/users/me/resubmit']").exists())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth").exists())
                .andReturn();

        System.out.println("OPENAPI_DOCS_PATHS_START");
        com.fasterxml.jackson.databind.JsonNode rootNode = new com.fasterxml.jackson.databind.ObjectMapper().readTree(result.getResponse().getContentAsString());
        java.util.Iterator<String> fieldNames = rootNode.get("paths").fieldNames();
        while (fieldNames.hasNext()) {
            String path = fieldNames.next();
            com.fasterxml.jackson.databind.JsonNode pathNode = rootNode.get("paths").get(path);
            java.util.Iterator<String> methodNames = pathNode.fieldNames();
            while (methodNames.hasNext()) {
                String method = methodNames.next().toUpperCase();
                System.out.println(method + " " + path);
            }
        }
        System.out.println("OPENAPI_DOCS_PATHS_END");
    }

    @Test
    @DisplayName("Swagger UI HTML page is accessible")
    void shouldServeSwaggerUiHtml() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }
}
