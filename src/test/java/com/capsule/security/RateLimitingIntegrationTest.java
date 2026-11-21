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

    @Test
    @DisplayName("Case-variant and whitespace-padded emails count toward the same account rate limit key")
    void shouldCountCaseVariantEmailsAsOneKey() throws Exception {
        rateLimiterService.setIpMaxRequests(100);
        rateLimiterService.setEmailMaxRequests(2);

        // Attempt 1: Uppercase
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"CaseTest@capsule.lk\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());

        // Attempt 2: Lowercase
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"casetest@capsule.lk\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());

        // Attempt 3: All caps should be rate-limited (429) with Retry-After header
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"CASETEST@CAPSULE.LK\",\"password\":\"wrong\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.message", containsString("Rate limit exceeded for account")));
    }

    @Test
    @DisplayName("Key store remains bounded and does not grow past maximum size under 100,000 distinct email keys")
    void shouldKeepKeyStoreBoundedUnderHighCardinality() {
        RateLimiterService boundedLimiter = RateLimiterService.createForTesting(5_000L);
        boundedLimiter.setEnabled(true);

        for (int i = 0; i < 100_000; i++) {
            boundedLimiter.checkEmailLimit("user" + i + "@attack.com", "/api/v1/auth/login");
        }

        boundedLimiter.cleanUp();
        long finalSize = boundedLimiter.getCacheSize();
        org.assertj.core.api.Assertions.assertThat(finalSize).isLessThanOrEqualTo(5_000L);
    }

    @Test
    @DisplayName("Concurrent requests from 200 threads against a limit of 5 allows exactly 5")
    void shouldAllowExactlyLimitUnderHighConcurrency() throws Exception {
        int threads = 200;
        int limit = 5;
        int windowSeconds = 60;
        String key = "test:concurrent:ip:" + java.util.UUID.randomUUID();

        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(threads);
        java.util.concurrent.CountDownLatch startLatch = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch doneLatch = new java.util.concurrent.CountDownLatch(threads);
        java.util.concurrent.atomic.AtomicInteger allowedCount = new java.util.concurrent.atomic.AtomicInteger(0);
        java.util.concurrent.atomic.AtomicInteger rejectedCount = new java.util.concurrent.atomic.AtomicInteger(0);

        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    RateLimiterService.RateLimitResult result = rateLimiterService.tryAcquire(key, limit, windowSeconds);
                    if (result.allowed()) {
                        allowedCount.incrementAndGet();
                    } else {
                        rejectedCount.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        boolean completed = doneLatch.await(15, java.util.concurrent.TimeUnit.SECONDS);
        executor.shutdown();

        org.assertj.core.api.Assertions.assertThat(completed).isTrue();
        org.assertj.core.api.Assertions.assertThat(allowedCount.get()).isEqualTo(5);
        org.assertj.core.api.Assertions.assertThat(rejectedCount.get()).isEqualTo(195);
    }

    @Test
    @DisplayName("Fixed window resets counter after window expires according to injected Clock")
    void shouldResetWindowAfterExpiryUsingClock() {
        java.time.Instant initialTime = java.time.Instant.parse("2026-11-19T10:00:00Z");
        java.time.ZoneId zone = java.time.ZoneOffset.UTC;

        java.util.concurrent.atomic.AtomicReference<java.time.Instant> currentInstant =
                new java.util.concurrent.atomic.AtomicReference<>(initialTime);
        java.time.Clock testClock = new java.time.Clock() {
            @Override
            public java.time.ZoneId getZone() {
                return zone;
            }

            @Override
            public java.time.Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public java.time.Instant instant() {
                return currentInstant.get();
            }
        };

        RateLimiterService clockLimiter = RateLimiterService.createForTesting(testClock);
        clockLimiter.setEnabled(true);
        String key = "test:clock:key:" + java.util.UUID.randomUUID();
        int limit = 3;
        int windowSeconds = 60;

        // Consume all 3 requests within current window
        for (int i = 0; i < 3; i++) {
            RateLimiterService.RateLimitResult res = clockLimiter.tryAcquire(key, limit, windowSeconds);
            org.assertj.core.api.Assertions.assertThat(res.allowed()).isTrue();
        }

        // 4th request in the same window is rejected
        RateLimiterService.RateLimitResult blockedRes = clockLimiter.tryAcquire(key, limit, windowSeconds);
        org.assertj.core.api.Assertions.assertThat(blockedRes.allowed()).isFalse();
        org.assertj.core.api.Assertions.assertThat(blockedRes.retryAfterSeconds()).isGreaterThan(0);

        // Advance clock past the 60-second window
        currentInstant.set(initialTime.plusSeconds(61));

        // Window has expired -> counter reset -> next request is allowed
        RateLimiterService.RateLimitResult resetRes = clockLimiter.tryAcquire(key, limit, windowSeconds);
        org.assertj.core.api.Assertions.assertThat(resetRes.allowed()).isTrue();
    }

    @Test
    @DisplayName("Spoofed leftmost IP in X-Forwarded-For does not bypass IP rate limit when trust-proxy is true")
    void shouldNotAllowSpoofedFirstXffHeaderToBypassRateLimit() throws Exception {
        rateLimiterService.setTrustProxy(true);
        rateLimiterService.setTrustedProxyHops(1);
        String payload = "{\"email\":\"proxy-spoof@test.com\",\"password\":\"wrong\"}";

        // Attacker attempts to rotate leftmost IP on each request while real client IP is 203.0.113.195
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .header("X-Forwarded-For", "198.51.100." + i + ", 203.0.113.195")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isUnauthorized());
        }

        // 4th request from same real client with a different spoofed leftmost IP is still rate limited (429)
        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", "198.51.100.99, 203.0.113.195")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.message", containsString("Rate limit exceeded for IP")));
    }

    @Test
    @DisplayName("Caffeine cache expiry preserves window state so a 1-hour window keeps counting after 20 minutes")
    void shouldKeepCountingAfterTwentyMinutesInOneHourWindowWithFakeTicker() {
        java.util.concurrent.atomic.AtomicLong nanoTime = new java.util.concurrent.atomic.AtomicLong(1_000_000_000_000L);
        com.github.benmanes.caffeine.cache.Ticker fakeTicker = nanoTime::get;

        java.time.Instant startInstant = java.time.Instant.ofEpochMilli(nanoTime.get() / 1_000_000L);
        java.util.concurrent.atomic.AtomicReference<java.time.Instant> clockInstant =
                new java.util.concurrent.atomic.AtomicReference<>(startInstant);

        java.time.Clock testClock = new java.time.Clock() {
            @Override public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
            @Override public java.time.Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public java.time.Instant instant() { return clockInstant.get(); }
        };

        // Window = 1 hour (3600s), limit = 5 requests. Cache expiry derived as 3600 + 300 = 3900s (> 1 hour)
        int oneHourSeconds = 3600;
        RateLimiterService longWindowLimiter = RateLimiterService.createForTesting(testClock, fakeTicker, oneHourSeconds);
        longWindowLimiter.setEnabled(true);
        String key = "ip:long-window:test-ip";

        // Request 1 at T=0
        RateLimiterService.RateLimitResult res1 = longWindowLimiter.tryAcquire(key, 5, oneHourSeconds);
        org.assertj.core.api.Assertions.assertThat(res1.allowed()).isTrue();

        // Advance 20 minutes (1200 seconds)
        long twentyMinutesNanos = 20L * 60L * 1_000_000_000L;
        nanoTime.addAndGet(twentyMinutesNanos);
        clockInstant.set(startInstant.plusSeconds(1200));

        // Request 2 at T=20 minutes. State must NOT be evicted by a 15-minute default expiry!
        RateLimiterService.RateLimitResult res2 = longWindowLimiter.tryAcquire(key, 5, oneHourSeconds);
        org.assertj.core.api.Assertions.assertThat(res2.allowed()).isTrue();

        // Requests 3, 4, 5
        longWindowLimiter.tryAcquire(key, 5, oneHourSeconds);
        longWindowLimiter.tryAcquire(key, 5, oneHourSeconds);
        RateLimiterService.RateLimitResult res5 = longWindowLimiter.tryAcquire(key, 5, oneHourSeconds);
        org.assertj.core.api.Assertions.assertThat(res5.allowed()).isTrue();

        // 6th request at T=20 minutes in 1-hour window must be rejected
        RateLimiterService.RateLimitResult res6 = longWindowLimiter.tryAcquire(key, 5, oneHourSeconds);
        org.assertj.core.api.Assertions.assertThat(res6.allowed()).isFalse();

        // Advance past 1-hour window (to 61 minutes = 3660s)
        long fortyOneMinutesNanos = 41L * 60L * 1_000_000_000L;
        nanoTime.addAndGet(fortyOneMinutesNanos);
        clockInstant.set(startInstant.plusSeconds(3660));

        // Window expired -> new window allows request
        RateLimiterService.RateLimitResult resAfterWindow = longWindowLimiter.tryAcquire(key, 5, oneHourSeconds);
        org.assertj.core.api.Assertions.assertThat(resAfterWindow.allowed()).isTrue();
    }

    @Test
    @DisplayName("Startup fails if configured cache expiry is shorter than longest window plus margin")
    void shouldFailInitializationWhenCacheExpiryIsShorterThanWindowPlusMargin() {
        // window = 60s, margin = 300s -> min required = 360s. Configured = 100s -> should fail
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                RateLimiterService.createForTesting(100L, 60, 300))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be at least the longest configured window");
    }
}
