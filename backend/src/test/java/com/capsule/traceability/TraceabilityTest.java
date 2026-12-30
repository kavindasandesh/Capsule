package com.capsule.traceability;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "capsule.jobs.enabled=false",
        "capsule.docs.enabled=true"
})
@ActiveProfiles("test")
@Testcontainers
class TraceabilityTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    @DisplayName("Every endpoint and test method referenced in docs/traceability.yml exists in the codebase")
    @SuppressWarnings("unchecked")
    void shouldVerifyAllReferencedEndpointsAndTestMethodsExist() throws Exception {
        List<Map<String, Object>> requirements = loadRequirements();
        Set<String> registeredEndpoints = collectRegisteredEndpoints();

        List<String> missingEndpoints = new ArrayList<>();
        List<String> missingMethods = new ArrayList<>();
        List<String> dishonestRequirements = new ArrayList<>();

        for (Map<String, Object> req : requirements) {
            String id = (String) req.get("id");
            String status = (String) req.get("status");

            // ----- Honesty check for IMPLEMENTED status -----
            if ("IMPLEMENTED".equalsIgnoreCase(status)) {
                List<String> testMethods = (List<String>) req.get("testMethods");
                List<String> endpoints = (List<String>) req.get("endpoints");
                Object configItem = req.get("configItem");

                boolean hasTestMethod = testMethods != null && !testMethods.isEmpty();
                boolean hasEndpointOrConfig = (endpoints != null && !endpoints.isEmpty())
                        || (configItem != null && !configItem.toString().isBlank());

                if (!hasTestMethod) {
                    dishonestRequirements.add(id + " marked IMPLEMENTED but has no test methods");
                }
                if (!hasEndpointOrConfig) {
                    dishonestRequirements.add(id + " marked IMPLEMENTED but has neither endpoints nor configItem");
                }
            }

            // ----- Endpoint existence check -----
            List<String> endpoints = (List<String>) req.get("endpoints");
            if (endpoints != null) {
                for (String endpoint : endpoints) {
                    if (endpoint.contains("/actuator/")) {
                        continue; // Actuator endpoints managed by Spring Boot Actuator
                    }
                    if (isConfigItem(endpoint)) {
                        continue; // config: entries are property keys, not MVC mappings
                    }
                    if (!registeredEndpoints.contains(endpoint)) {
                        missingEndpoints.add(id + " -> " + endpoint);
                    }
                }
            }

            // ----- Test method existence check (exact name required) -----
            List<String> testMethods = (List<String>) req.get("testMethods");
            if (testMethods != null) {
                for (String tm : testMethods) {
                    String[] parts = tm.split("#");
                    if (parts.length != 2) {
                        missingMethods.add(id + " -> malformed testMethod reference (expected Class#method): " + tm);
                        continue;
                    }
                    String className = parts[0];
                    String methodName = parts[1];

                    try {
                        Class<?> clazz = Class.forName(className);
                        if (!findMethodRecursively(clazz, methodName)) {
                            missingMethods.add(id + " -> method missing by exact name: " + tm);
                        }
                    } catch (ClassNotFoundException e) {
                        missingMethods.add(id + " -> class not found: " + className);
                    }
                }
            }
        }

        assertThat(dishonestRequirements)
                .as("Every IMPLEMENTED requirement must reference at least one test method and one endpoint (or configItem)")
                .isEmpty();

        assertThat(missingEndpoints)
                .as("All referenced endpoints must exist in RequestMappingHandlerMapping")
                .isEmpty();

        assertThat(missingMethods)
                .as("All referenced test methods must exist in test classes (exact method name)")
                .isEmpty();
    }

    // ---------------------------------------------------------------------------
    // Helper: collect all Spring MVC registered endpoints
    // ---------------------------------------------------------------------------
    private Set<String> collectRegisteredEndpoints() {
        Set<String> registeredEndpoints = new HashSet<>();
        for (RequestMappingInfo info : handlerMapping.getHandlerMethods().keySet()) {
            Set<String> patterns = info.getPatternValues();
            Set<RequestMethod> methods = info.getMethodsCondition().getMethods();

            for (String pattern : patterns) {
                if (methods.isEmpty()) {
                    for (RequestMethod m : RequestMethod.values()) {
                        registeredEndpoints.add(m.name() + " " + pattern);
                    }
                } else {
                    for (RequestMethod m : methods) {
                        registeredEndpoints.add(m.name() + " " + pattern);
                    }
                }
            }
        }
        return registeredEndpoints;
    }

    // ---------------------------------------------------------------------------
    // Helper: load and parse docs/traceability.yml
    // ---------------------------------------------------------------------------
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> loadRequirements() throws Exception {
        Path ymlPath = Path.of("docs", "traceability.yml");
        assertThat(ymlPath).as("docs/traceability.yml must exist").exists();
        Yaml yaml = new Yaml();
        Map<String, Object> data;
        try (InputStream in = Files.newInputStream(ymlPath)) {
            data = yaml.load(in);
        }
        assertThat(data).containsKey("requirements");
        List<Map<String, Object>> requirements = (List<Map<String, Object>>) data.get("requirements");
        assertThat(requirements).isNotEmpty();
        return requirements;
    }

    // ---------------------------------------------------------------------------
    // Helper: resolve a "METHOD /path" endpoint reference.
    // Entries starting with "config:" are configuration items, not MVC endpoints.
    // ---------------------------------------------------------------------------
    private boolean isConfigItem(String endpoint) {
        return endpoint != null && endpoint.startsWith("config:");
    }

    // ---------------------------------------------------------------------------
    // Helper: check whether a method exists on a class (including nested classes)
    // ---------------------------------------------------------------------------
    private boolean findMethodRecursively(Class<?> clazz, String methodName) {
        for (Method m : clazz.getDeclaredMethods()) {
            if (m.getName().equals(methodName)) {
                return true;
            }
        }
        for (Class<?> nested : clazz.getDeclaredClasses()) {
            if (findMethodRecursively(nested, methodName)) {
                return true;
            }
        }
        return false;
    }

    // ===========================================================================
    // NEGATIVE TEST A: a fake method name must be rejected by the checker
    // ===========================================================================
    @Test
    @DisplayName("Negative: checker rejects a fake method name that does not exist on the class")
    void shouldRejectFakeMethodName() throws ClassNotFoundException {
        // A real class that definitely does NOT have a method called "thisMethodDoesNotExist_xyz"
        Class<?> realClass = Class.forName("com.capsule.auth.AuthIntegrationTest");
        boolean found = findMethodRecursively(realClass, "thisMethodDoesNotExist_xyz");
        assertThat(found)
                .as("findMethodRecursively must return false for a method that does not exist")
                .isFalse();
    }

    // ===========================================================================
    // NEGATIVE TEST B: a fake endpoint must NOT be in the Spring MVC mappings
    // ===========================================================================
    @Test
    @DisplayName("Negative: checker rejects a fake endpoint not registered in Spring MVC")
    void shouldRejectFakeEndpoint() {
        Set<String> registeredEndpoints = collectRegisteredEndpoints();
        String fakeEndpoint = "DELETE /api/v1/this/endpoint/does/not/exist/xyz";
        assertThat(registeredEndpoints)
                .as("A fabricated endpoint must not appear in RequestMappingHandlerMapping")
                .doesNotContain(fakeEndpoint);
    }

    // ===========================================================================
    // NEGATIVE TEST C: traceability.yml must contain each user-defined FR id
    // ===========================================================================
    @Test
    @DisplayName("Negative: traceability.yml must declare all required FR and NFR ids")
    @SuppressWarnings("unchecked")
    void shouldContainAllRequiredIds() throws Exception {
        List<Map<String, Object>> requirements = loadRequirements();
        List<String> ids = new ArrayList<>();
        for (Map<String, Object> req : requirements) {
            ids.add((String) req.get("id"));
        }
        // The 13 FRs and 8 NFRs the user defined
        List<String> required = List.of(
                "FR1", "FR2", "FR3", "FR4", "FR5", "FR6", "FR7",
                "FR8", "FR9", "FR10", "FR11", "FR12", "FR13",
                "NFR1", "NFR2", "NFR3", "NFR4", "NFR5", "NFR6", "NFR7", "NFR8"
        );
        assertThat(ids).as("traceability.yml must contain all required FR/NFR ids").containsAll(required);
    }

    // ===========================================================================
    // DOCS EXISTENCE TEST: every docs/ path mentioned in traceability.yml exists
    // ===========================================================================
    @Test
    @DisplayName("Every docs/ file path mentioned in docs/traceability.yml exists on disk")
    void shouldVerifyAllReferencedDocsFilesExist() throws Exception {
        Path ymlPath = Path.of("docs", "traceability.yml");
        assertThat(ymlPath).exists();
        String content = Files.readString(ymlPath);

        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("docs/[A-Za-z0-9_./\\-]+");
        java.util.regex.Matcher matcher = pattern.matcher(content);

        Set<String> docPaths = new HashSet<>();
        while (matcher.find()) {
            String path = matcher.group().replaceAll("[.,;)\\s]+$", "");
            docPaths.add(path);
        }

        assertThat(docPaths)
                .as("traceability.yml must mention at least one docs/ reference")
                .isNotEmpty();

        List<String> missingFiles = new ArrayList<>();
        for (String path : docPaths) {
            if (!Files.exists(Path.of(path))) {
                missingFiles.add(path);
            }
        }

        assertThat(missingFiles)
                .as("All docs/ file paths referenced in docs/traceability.yml must exist on disk")
                .isEmpty();
    }
}
