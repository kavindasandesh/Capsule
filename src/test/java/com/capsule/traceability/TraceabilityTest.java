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
    void shouldVerifyAllReferencedEndpointsAndTestMethodsExist() throws Exception {
        Path ymlPath = Path.of("docs", "traceability.yml");
        assertThat(ymlPath)
                .as("docs/traceability.yml must exist")
                .exists();

        Yaml yaml = new Yaml();
        Map<String, Object> data;
        try (InputStream in = Files.newInputStream(ymlPath)) {
            data = yaml.load(in);
        }

        assertThat(data).containsKey("requirements");
        List<Map<String, Object>> requirements = (List<Map<String, Object>>) data.get("requirements");
        assertThat(requirements).isNotEmpty();

        // 1. Collect all Spring MVC registered endpoints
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

        // 2. Validate all endpoints and test methods
        List<String> missingEndpoints = new ArrayList<>();
        List<String> missingMethods = new ArrayList<>();
        List<String> dishonestRequirements = new ArrayList<>();

        for (Map<String, Object> req : requirements) {
            String id = (String) req.get("id");
            String status = (String) req.get("status");

            // Honesty check for IMPLEMENTED status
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

            // Endpoints check
            List<String> endpoints = (List<String>) req.get("endpoints");
            if (endpoints != null) {
                for (String endpoint : endpoints) {
                    if (endpoint.contains("/actuator/")) {
                        continue; // Actuator endpoints managed by Spring Boot Actuator
                    }
                    if (!registeredEndpoints.contains(endpoint)) {
                        missingEndpoints.add(id + " -> " + endpoint);
                    }
                }
            }

            // Test methods check
            List<String> testMethods = (List<String>) req.get("testMethods");
            if (testMethods != null) {
                for (String tm : testMethods) {
                    String[] parts = tm.split("#");
                    String className = parts[0];
                    String methodName = parts[1];

                    try {
                        Class<?> clazz = Class.forName(className);
                        if (!findMethodRecursively(clazz, methodName)) {
                            missingMethods.add(id + " -> method missing: " + tm);
                        }
                    } catch (ClassNotFoundException e) {
                        missingMethods.add(id + " -> class missing: " + className);
                    }
                }
            }
        }

        assertThat(dishonestRequirements)
                .as("Every IMPLEMENTED requirement must reference at least one test method and one endpoint (or config item)")
                .isEmpty();

        assertThat(missingEndpoints)
                .as("All referenced endpoints must exist in RequestMappingHandlerMapping")
                .isEmpty();

        assertThat(missingMethods)
                .as("All referenced test methods must exist in test classes")
                .isEmpty();
    }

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
}
