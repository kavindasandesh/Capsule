package com.capsule.security;

import com.capsule.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RateLimitingIntegrationTest {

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
    private RateLimiterService rateLimiterService;

    @BeforeEach
    void setUp() {
        rateLimiterService.reset();
        rateLimiterService.setEnabled(true);
        rateLimiterService.setIpMaxRequests(3);
        rateLimiterService.setIpWindowSeconds(60);
        rateLimiterService.setEmailMaxRequests(10);
        rateLimiterService.setEmailWindowSeconds(60);
        rateLimiterService.setTrustProxy(false);
    }

    @Test
    @DisplayName("IP rate limit returns 429 and Retry-After header when exceeded")
    void shouldReturn429WhenIpLimitExceeded() throws Exception {
        String payload = "{\"email\":\"ratelimit1@test.com\",\"password\":\"wrong\"}";

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .with(request -> {
                                request.setRemoteAddr("10.0.0.1");
                                return request;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/auth/login")
                        .with(request -> {
                            request.setRemoteAddr("10.0.0.1");
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.message", containsString("Rate limit exceeded for IP")));
    }

    @Test
    @DisplayName("Email rate limit returns 429 when single account is attacked across different IPs")
    void shouldReturn429WhenEmailLimitExceededAcrossDifferentIps() throws Exception {
        rateLimiterService.setIpMaxRequests(100); // relax IP limit to test email limit
        rateLimiterService.setEmailMaxRequests(2);
        String email = "target-account@test.com";
        String payload = "{\"email\":\"" + email + "\",\"password\":\"wrong\"}";

        for (int i = 0; i < 2; i++) {
            final String ip = "10.0.1." + i;
            mockMvc.perform(post("/api/v1/auth/login")
                            .with(request -> {
                                request.setRemoteAddr(ip);
                                return request;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isUnauthorized());
        }

        // 3rd attempt from another IP with same email should trigger account rate limit
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(request -> {
                            request.setRemoteAddr("10.0.1.99");
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.message", containsString("Rate limit exceeded for account")));
    }

    @Test
    @DisplayName("Rate limiting one client does not affect another client")
    void shouldIsolateClients() throws Exception {
        String client1Payload = "{\"email\":\"client1@test.com\",\"password\":\"wrong\"}";
        String client2Payload = "{\"email\":\"client2@test.com\",\"password\":\"wrong\"}";

        // Exhaust client 1
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .with(request -> {
                                request.setRemoteAddr("10.0.0.10");
                                return request;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(client1Payload))
                    .andExpect(status().isUnauthorized());
        }

        // Client 1 is rate limited
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(request -> {
                            request.setRemoteAddr("10.0.0.10");
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(client1Payload))
                .andExpect(status().isTooManyRequests());

        // Client 2 on different IP and email is unaffected
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(request -> {
                            request.setRemoteAddr("10.0.0.20");
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(client2Payload))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Respects trust-proxy configuration for X-Forwarded-For header")
    void shouldRespectTrustProxyConfiguration() throws Exception {
        rateLimiterService.setTrustProxy(true);
        String payload = "{\"email\":\"proxy-test@test.com\",\"password\":\"wrong\"}";

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .header("X-Forwarded-For", "203.0.113.195, 10.0.0.1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isUnauthorized());
        }

        // 4th request from same X-Forwarded-For should be rate limited
        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", "203.0.113.195, 10.0.0.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isTooManyRequests());
    }
}
