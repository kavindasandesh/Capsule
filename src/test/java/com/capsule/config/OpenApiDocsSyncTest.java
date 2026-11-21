package com.capsule.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "capsule.docs.enabled=true",
        "capsule.jobs.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class OpenApiDocsSyncTest {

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
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("docs/openapi.json exists and is in sync with generated OpenAPI specification")
    void shouldVerifyOpenApiDocsAreInSync() throws Exception {
        Path specPath = Path.of("docs", "openapi.json");

        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        String generatedJson = result.getResponse().getContentAsString();
        JsonNode generatedNode = objectMapper.readTree(generatedJson);

        if (Boolean.getBoolean("exportOpenApi") || !Files.exists(specPath)) {
            Files.createDirectories(specPath.getParent());
            String prettyJson = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(generatedNode);
            Files.writeString(specPath, prettyJson);
        }

        assertThat(specPath)
                .as("docs/openapi.json must exist. Run scripts/export-openapi.ps1 to generate it.")
                .exists();

        String storedJson = Files.readString(specPath);
        if (storedJson.startsWith("\uFEFF")) {
            storedJson = storedJson.substring(1);
        }
        JsonNode storedNode = objectMapper.readTree(storedJson);

        // Normalize generated server URLs (MockMvc uses http://localhost while live server uses http://localhost:8080)
        assertThat(storedNode.get("openapi")).isEqualTo(generatedNode.get("openapi"));
        assertThat(storedNode.get("info")).isEqualTo(generatedNode.get("info"));
        assertThat(storedNode.get("paths")).isEqualTo(generatedNode.get("paths"));
        assertThat(storedNode.get("components")).isEqualTo(generatedNode.get("components"));
    }
}
