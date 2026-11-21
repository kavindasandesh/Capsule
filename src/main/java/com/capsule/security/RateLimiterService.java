package com.capsule.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;

/**
 * Thread-safe in-memory rate limiter using a fixed-window counter backed by a single
 * bounded, expiring Caffeine cache of WindowState objects updated atomically via
 * Cache.asMap().compute.
 *
 * Algorithm: Fixed-Window Counter.
 * For each rate limit key (e.g. per-IP or per-email endpoint combination), a single
 * WindowState object stores the epoch millisecond start timestamp of the current window
 * and the request count within that window.
 *
 * Atomicity: All state checks and counter increments occur inside Caffeine's atomic
 * compute function (Cache.asMap().compute), eliminating race conditions across concurrent
 * threads and preventing cache drift.
 *
 * Cache Expiry: The Caffeine cache eviction duration is derived from the longest
 * configured window plus a safety margin (default 300s). Startup fails if any explicitly
 * configured cache expiry is shorter than the longest window plus margin, ensuring keys
 * are never prematurely evicted mid-window.
 */
@Slf4j
@Service
@Getter
@Setter
public class RateLimiterService {

    public static final long DEFAULT_MAX_CACHE_SIZE = 10_000L;

    @Value("${capsule.rate-limit.enabled:true}")
    private boolean enabled = true;

    private int ipMaxRequests;
    private int ipWindowSeconds;
    private int emailMaxRequests;
    private int emailWindowSeconds;
    private boolean trustProxy;
    private int trustedProxyHops;
    private long cacheExpirySeconds;
    private long cacheExpiryMarginSeconds;

    /**
     * Fixed-window state tracking the window's starting epoch millisecond and request count.
     */
    public record WindowState(long windowStartMillis, int count) {}

    public record RateLimitResult(boolean allowed, long retryAfterSeconds) {}

    private final Cache<String, WindowState> cache;
    private Clock clock;
    private final Ticker ticker;

    /**
     * Single constructor configuring all properties and building the bounded Caffeine cache.
     */
    @Autowired
    public RateLimiterService(
            @Autowired(required = false) Clock clock,
            @Autowired(required = false) Ticker ticker,
            @Value("${capsule.rate-limit.max-cache-size:10000}") long maxCacheSize,
            @Value("${capsule.rate-limit.ip.max-requests:60}") int ipMaxRequests,
            @Value("${capsule.rate-limit.ip.window-seconds:60}") int ipWindowSeconds,
            @Value("${capsule.rate-limit.email.max-requests:10}") int emailMaxRequests,
            @Value("${capsule.rate-limit.email.window-seconds:60}") int emailWindowSeconds,
            @Value("${capsule.security.trust-proxy:false}") boolean trustProxy,
            @Value("${capsule.security.trusted-proxy-hops:1}") int trustedProxyHops,
            @Value("${capsule.rate-limit.cache-expiry-seconds:0}") long configuredCacheExpirySeconds,
            @Value("${capsule.rate-limit.cache-expiry-margin-seconds:300}") long cacheExpiryMarginSeconds) {

        this.clock = clock != null ? clock : Clock.systemUTC();
        this.ticker = ticker != null ? ticker : Ticker.systemTicker();
        this.ipMaxRequests = ipMaxRequests;
        this.ipWindowSeconds = ipWindowSeconds;
        this.emailMaxRequests = emailMaxRequests;
        this.emailWindowSeconds = emailWindowSeconds;
        this.trustProxy = trustProxy;
        this.trustedProxyHops = Math.max(1, trustedProxyHops);
        this.cacheExpiryMarginSeconds = cacheExpiryMarginSeconds > 0 ? cacheExpiryMarginSeconds : 300;

        long maxWindow = Math.max(this.ipWindowSeconds, this.emailWindowSeconds);
        long requiredMinExpiry = maxWindow + this.cacheExpiryMarginSeconds;

        if (configuredCacheExpirySeconds > 0 && configuredCacheExpirySeconds < requiredMinExpiry) {
            throw new IllegalStateException(String.format(
                    "Rate limiter cache expiry (%ds) must be at least the longest configured window (%ds) plus margin (%ds) = %ds",
                    configuredCacheExpirySeconds, maxWindow, this.cacheExpiryMarginSeconds, requiredMinExpiry));
        }

        this.cacheExpirySeconds = configuredCacheExpirySeconds > 0 ? configuredCacheExpirySeconds : requiredMinExpiry;

        this.cache = Caffeine.newBuilder()
                .maximumSize(maxCacheSize > 0 ? maxCacheSize : DEFAULT_MAX_CACHE_SIZE)
                .expireAfterAccess(Duration.ofSeconds(this.cacheExpirySeconds))
                .ticker(this.ticker)
                .build();
    }

    /**
     * Testing factory for a simple clock-controlled limiter with default parameters.
     */
    public static RateLimiterService createForTesting(Clock clock) {
        return new RateLimiterService(clock, null, DEFAULT_MAX_CACHE_SIZE, 60, 60, 10, 60, false, 1, 0, 300);
    }

    /**
     * Testing factory for a bounded limiter with custom max cache size.
     */
    public static RateLimiterService createForTesting(long maxCacheSize) {
        return new RateLimiterService(null, null, maxCacheSize, 60, 60, 10, 60, false, 1, 0, 300);
    }

    /**
     * Testing factory with controllable Clock, Caffeine Ticker, and custom window settings.
     */
    public static RateLimiterService createForTesting(Clock clock, Ticker ticker, int windowSeconds) {
        return new RateLimiterService(clock, ticker, DEFAULT_MAX_CACHE_SIZE, 5, windowSeconds, 5, windowSeconds, false, 1, 0, 300);
    }

    /**
     * Testing factory to test cache expiry validation rules.
     */
    public static RateLimiterService createForTesting(long configuredExpiry, int windowSeconds, int margin) {
        return new RateLimiterService(null, null, DEFAULT_MAX_CACHE_SIZE, 5, windowSeconds, 5, windowSeconds, false, 1, configuredExpiry, margin);
    }

    /**
     * Atomically checks and updates the fixed-window counter for the given key.
     *
     * @param key           rate limit bucket key
     * @param maxRequests   maximum allowed requests within the fixed window
     * @param windowSeconds length of the fixed window in seconds
     * @return RateLimitResult indicating whether the request was allowed and retry-after seconds if blocked
     */
    public RateLimitResult tryAcquire(String key, int maxRequests, int windowSeconds) {
        if (!enabled) {
            return new RateLimitResult(true, 0);
        }

        long now = clock.millis();
        long windowMillis = windowSeconds * 1000L;

        final boolean[] allowed = new boolean[1];
        final long[] retryAfter = new long[1];

        // Single atomic compute call updates the fixed-window state
        cache.asMap().compute(key, (k, state) -> {
            if (state == null || (now - state.windowStartMillis()) >= windowMillis) {
                // Fixed window expired or key newly registered -> start new fixed window
                allowed[0] = true;
                retryAfter[0] = 0;
                return new WindowState(now, 1);
            }

            if (state.count() < maxRequests) {
                // Request fits within current fixed window limit -> increment counter
                allowed[0] = true;
                retryAfter[0] = 0;
                return new WindowState(state.windowStartMillis(), state.count() + 1);
            } else {
                // Fixed window quota exhausted -> reject request and compute retry-after seconds
                allowed[0] = false;
                long remainingMillis = (state.windowStartMillis() + windowMillis) - now;
                retryAfter[0] = Math.max(1, (remainingMillis + 999) / 1000);
                return state;
            }
        });

        return new RateLimitResult(allowed[0], retryAfter[0]);
    }

    public RateLimitResult checkIpLimit(String clientIp, String endpoint) {
        String key = "ip:" + endpoint + ":" + clientIp;
        return tryAcquire(key, ipMaxRequests, ipWindowSeconds);
    }

    public RateLimitResult checkEmailLimit(String email, String endpoint) {
        if (email == null) {
            return new RateLimitResult(true, 0);
        }
        String normalizedEmail = email.trim().toLowerCase();
        String key = "email:" + endpoint + ":" + normalizedEmail;
        return tryAcquire(key, emailMaxRequests, emailWindowSeconds);
    }

    public String resolveClientIp(HttpServletRequest request) {
        if (trustProxy) {
            String xff = request.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                String[] parts = xff.split(",");
                int hops = Math.max(1, trustedProxyHops);
                int targetIndex = Math.max(0, parts.length - hops);
                return parts[targetIndex].trim();
            }
        }
        return request.getRemoteAddr();
    }

    public void cleanUp() {
        cache.cleanUp();
    }

    public long getCacheSize() {
        cache.cleanUp();
        return cache.estimatedSize();
    }

    public void reset() {
        cache.invalidateAll();
    }
}
