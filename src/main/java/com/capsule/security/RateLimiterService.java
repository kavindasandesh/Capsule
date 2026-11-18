package com.capsule.security;

import jakarta.servlet.http.HttpServletRequest;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Thread-safe in-memory rate limiter using sliding-window logs.
 * Note: Single instance in-memory rate limiting.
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

    private final ConcurrentHashMap<String, ConcurrentLinkedQueue<Long>> requestLogs = new ConcurrentHashMap<>();

    public record RateLimitResult(boolean allowed, long retryAfterSeconds) {}

    public RateLimitResult tryAcquire(String key, int maxRequests, int windowSeconds) {
        if (!enabled) {
            return new RateLimitResult(true, 0);
        }
        long now = System.currentTimeMillis();
        long windowMillis = windowSeconds * 1000L;
        long windowStart = now - windowMillis;

        ConcurrentLinkedQueue<Long> queue = requestLogs.computeIfAbsent(key, k -> new ConcurrentLinkedQueue<>());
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
        String key = "email:" + endpoint + ":" + email.trim().toLowerCase();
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

    public void reset() {
        requestLogs.clear();
    }
}
