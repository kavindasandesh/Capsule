package com.capsule.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Thread-safe in-memory rate limiter using sliding-window logs backed by a bounded,
 * expiring Caffeine cache to prevent memory exhaustion under high unique-key cardinality.
 */
@Slf4j
@Service
@Getter
@Setter
public class RateLimiterService {

    @Value("${capsule.rate-limit.enabled:true}")
    private boolean enabled;

    @Value("${capsule.rate-limit.ip.max-requests:60}")
    private int ipMaxRequests;

    @Value("${capsule.rate-limit.ip.window-seconds:60}")
    private int ipWindowSeconds;

    @Value("${capsule.rate-limit.email.max-requests:10}")
    private int emailMaxRequests;

    @Value("${capsule.rate-limit.email.window-seconds:60}")
    private int emailWindowSeconds;

    @Value("${capsule.security.trust-proxy:false}")
    private boolean trustProxy;

    public static final long DEFAULT_MAX_CACHE_SIZE = 10_000L;

    private final Cache<String, ConcurrentLinkedQueue<Long>> requestLogs;

    public RateLimiterService() {
        this(DEFAULT_MAX_CACHE_SIZE);
    }

    public RateLimiterService(long maxCacheSize) {
        this.requestLogs = Caffeine.newBuilder()
                .maximumSize(maxCacheSize)
                .expireAfterAccess(Duration.ofMinutes(15))
                .build();
    }

    public record RateLimitResult(boolean allowed, long retryAfterSeconds) {}

    public RateLimitResult tryAcquire(String key, int maxRequests, int windowSeconds) {
        if (!enabled) {
            return new RateLimitResult(true, 0);
        }
        long now = System.currentTimeMillis();
        long windowMillis = windowSeconds * 1000L;
        long windowStart = now - windowMillis;

        ConcurrentLinkedQueue<Long> queue = requestLogs.get(key, k -> new ConcurrentLinkedQueue<>());
        synchronized (queue) {
            while (!queue.isEmpty() && queue.peek() <= windowStart) {
                queue.poll();
            }
            if (queue.size() >= maxRequests) {
                Long oldest = queue.peek();
                long retryAfter = oldest != null ? Math.max(1, (oldest + windowMillis - now + 999) / 1000) : windowSeconds;
                return new RateLimitResult(false, retryAfter);
            }
            queue.add(now);
            return new RateLimitResult(true, 0);
        }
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
                return xff.split(",")[0].trim();
            }
        }
        return request.getRemoteAddr();
    }

    public long getCacheSize() {
        requestLogs.cleanUp();
        return requestLogs.estimatedSize();
    }

    public void reset() {
        requestLogs.invalidateAll();
    }
}
