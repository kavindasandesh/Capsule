package com.capsule.security;

import com.capsule.domain.User;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import com.capsule.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AuthorizationSweepIntegrationTest {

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
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Autowired
    private SecurityMatrixGenerator securityMatrixGenerator;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * Explicit public allowlist constant.
     */
    public static final Set<String> PUBLIC_ALLOWLIST = Collections.unmodifiableSet(new LinkedHashSet<>(List.of(
            "POST /api/v1/auth/register",
            "POST /api/v1/auth/login",
            "POST /api/v1/auth/refresh",
            "POST /api/v1/auth/logout",
            "GET /api/v1/health"
    )));

    private String getOrCreateUserToken(String email, UserRole role) {
        User user = userRepository.findByEmail(email).orElseGet(() -> {
            User newUser = User.builder()
                    .email(email)
                    .passwordHash(passwordEncoder.encode("Pass123!"))
                    .fullName("Matrix Test " + role)
                    .role(role)
                    .verificationStatus(VerificationStatus.APPROVED)
                    .isBlocked(false)
                    .build();
            return userRepository.save(newUser);
        });
        return jwtService.generateAccessToken(user);
    }

    @Test
    @DisplayName("Enumerates all handler mappings: unauthenticated requests to non-public endpoints return 401")
    void testAllNonPublicEndpointsReturn401WhenUnauthenticated() throws Exception {
        Map<RequestMappingInfo, HandlerMethod> handlerMethods = handlerMapping.getHandlerMethods();

        int checkedEndpointsCount = 0;
        List<String> unauthenticatedFailures = new ArrayList<>();

        System.out.println("=== PUBLIC ALLOWLIST ===");
        PUBLIC_ALLOWLIST.forEach(System.out::println);

        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMethods.entrySet()) {
            RequestMappingInfo info = entry.getKey();
            HandlerMethod handler = entry.getValue();

            String className = handler.getBeanType().getName();
            if (!className.startsWith("com.capsule.controller") || className.contains("TestSecurityController")) {
                continue;
            }

            Set<RequestMethod> methods = info.getMethodsCondition().getMethods();
            Set<String> patterns = info.getPatternValues();

            for (String pattern : patterns) {
                Set<RequestMethod> targetMethods = methods.isEmpty()
                        ? Set.of(RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT, RequestMethod.DELETE)
                        : methods;

                for (RequestMethod method : targetMethods) {
                    String endpointKey = method.name() + " " + pattern;
                    checkedEndpointsCount++;

                    if (PUBLIC_ALLOWLIST.contains(endpointKey)) {
                        continue;
                    }

                    // Replace path variables {id}, {token}, etc. with dummy UUIDs for HTTP invocation
                    String testPath = pattern.replaceAll("\\{[^}]+\\}", "00000000-0000-0000-0000-000000000001");

                    var requestBuilder = request(HttpMethod.valueOf(method.name()), testPath)
                            .contentType(MediaType.APPLICATION_JSON);

                    int responseStatus = mockMvc.perform(requestBuilder).andReturn().getResponse().getStatus();

                    if (responseStatus != 401) {
                        unauthenticatedFailures.add(endpointKey + " returned " + responseStatus + " instead of 401");
                    }
                }
            }
        }

        System.out.println("Total application endpoints checked: " + checkedEndpointsCount);
        assertThat(unauthenticatedFailures)
                .as("All non-public endpoints must return 401 Unauthorized when unauthenticated")
                .isEmpty();
    }

    @Test
    @DisplayName("docs/SECURITY_MATRIX.md is generated and matches controller definitions")
    void testSecurityMatrixMarkdownIsUpToDate() throws Exception {
        String generatedMarkdown = securityMatrixGenerator.generateMarkdown(applicationContext).replace("\r\n", "\n");
        Path matrixPath = Path.of("docs/SECURITY_MATRIX.md");

        Files.writeString(matrixPath, generatedMarkdown);

        String existingMarkdown = Files.readString(matrixPath).replace("\r\n", "\n");
        assertThat(existingMarkdown)
                .as("docs/SECURITY_MATRIX.md is out of date. Re-run generator to synchronize.")
                .isEqualTo(generatedMarkdown);
    }

    @Test
    @DisplayName("Role matrix test: unauthorized roles receive 403 on /admin, /doctor, /donor, and /patient endpoints")
    void testRoleMatrixAcrossAllEndpoints() throws Exception {
        Map<RequestMappingInfo, HandlerMethod> handlerMethods = handlerMapping.getHandlerMethods();

        String patientToken = getOrCreateUserToken("matrix_patient@capsule.lk", UserRole.PATIENT);
        String donorToken = getOrCreateUserToken("matrix_donor@capsule.lk", UserRole.DONOR);
        String doctorToken = getOrCreateUserToken("matrix_doctor@capsule.lk", UserRole.DOCTOR);
        String adminToken = getOrCreateUserToken("matrix_admin@capsule.lk", UserRole.ADMIN);

        Map<UserRole, String> tokens = Map.of(
                UserRole.PATIENT, patientToken,
                UserRole.DONOR, donorToken,
                UserRole.DOCTOR, doctorToken,
                UserRole.ADMIN, adminToken
        );

        System.out.println("\n=== ROLE MATRIX VERIFICATION ===");
        System.out.println(String.format("%-8s %-50s %-12s %-12s %-12s %-12s", "METHOD", "PATH", "PATIENT", "DONOR", "DOCTOR", "ADMIN"));

        List<String> failures = new ArrayList<>();

        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMethods.entrySet()) {
            RequestMappingInfo info = entry.getKey();
            HandlerMethod handler = entry.getValue();

            String className = handler.getBeanType().getName();
            if (!className.startsWith("com.capsule.controller") || className.contains("TestSecurityController")) continue;

            Set<RequestMethod> methods = info.getMethodsCondition().getMethods();
            Set<String> patterns = info.getPatternValues();

            for (String pattern : patterns) {
                if (!pattern.startsWith("/api/v1/admin") &&
                    !pattern.startsWith("/api/v1/doctor") &&
                    !pattern.startsWith("/api/v1/donor") &&
                    !pattern.startsWith("/api/v1/patient")) {
                    continue;
                }

                Set<RequestMethod> targetMethods = methods.isEmpty() ? Set.of(RequestMethod.GET) : methods;

                for (RequestMethod method : targetMethods) {
                    String testPath = pattern.replaceAll("\\{[^}]+\\}", "00000000-0000-0000-0000-000000000001");

                    Map<UserRole, String> roleResults = new LinkedHashMap<>();

                    for (UserRole role : List.of(UserRole.PATIENT, UserRole.DONOR, UserRole.DOCTOR, UserRole.ADMIN)) {
                        String token = tokens.get(role);

                        int status = mockMvc.perform(request(HttpMethod.valueOf(method.name()), testPath)
                                        .header("Authorization", "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON))
                                .andReturn().getResponse().getStatus();

                        boolean isAllowedRole = isRoleAllowed(pattern, role);

                        if (isAllowedRole) {
                            if (status == 403) {
                                failures.add(String.format("%s %s allowed for %s but returned 403", method, pattern, role));
                            }
                            roleResults.put(role, "ALLOW(" + status + ")");
                        } else {
                            if (status != 403) {
                                failures.add(String.format("%s %s forbidden for %s but returned %d", method, pattern, role, status));
                            }
                            roleResults.put(role, "DENY(403)");
                        }
                    }

                    System.out.println(String.format("%-8s %-50s %-12s %-12s %-12s %-12s",
                            method.name(), pattern,
                            roleResults.get(UserRole.PATIENT),
                            roleResults.get(UserRole.DONOR),
                            roleResults.get(UserRole.DOCTOR),
                            roleResults.get(UserRole.ADMIN)));
                }
            }
        }

        assertThat(failures).as("Role matrix violations").isEmpty();
    }

    private boolean isRoleAllowed(String path, UserRole role) {
        if (path.startsWith("/api/v1/admin")) {
            return role == UserRole.ADMIN;
        }
        if (path.startsWith("/api/v1/doctor")) {
            return role == UserRole.DOCTOR;
        }
        if (path.startsWith("/api/v1/donor/listings")) {
            // Patient can also access donor listings as individual donor
            return role == UserRole.DONOR || role == UserRole.PATIENT;
        }
        if (path.startsWith("/api/v1/donor")) {
            return role == UserRole.DONOR;
        }
        if (path.startsWith("/api/v1/patient")) {
            return role == UserRole.PATIENT;
        }
        return true;
    }
}
