package com.capsule.security;

import com.capsule.dto.ErrorResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;

@Slf4j
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final Set<String> RATE_LIMITED_PATHS = Set.of(
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/refresh"
    );

    private final RateLimiterService rateLimiterService;
    private final ObjectMapper objectMapper;

    public RateLimitingFilter(
            @org.springframework.beans.factory.annotation.Autowired(required = false) RateLimiterService rateLimiterService,
            @org.springframework.beans.factory.annotation.Autowired(required = false) ObjectMapper objectMapper) {
        this.rateLimiterService = rateLimiterService;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();
        if (rateLimiterService == null || !RATE_LIMITED_PATHS.contains(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        CachedBodyHttpServletRequest wrappedRequest = new CachedBodyHttpServletRequest(request);
        String clientIp = rateLimiterService.resolveClientIp(wrappedRequest);

        // 1. Check IP rate limit
        RateLimiterService.RateLimitResult ipResult = rateLimiterService.checkIpLimit(clientIp, path);
        if (!ipResult.allowed()) {
            writeRateLimitResponse(response, path, ipResult.retryAfterSeconds(), "Rate limit exceeded for IP. Please retry after " + ipResult.retryAfterSeconds() + " seconds.");
            return;
        }

        // 2. Check Email rate limit on login and register
        if ("/api/v1/auth/login".equals(path) || "/api/v1/auth/register".equals(path)) {
            String email = extractEmailFromBody(wrappedRequest.getCachedBody());
            if (email != null && !email.isBlank()) {
                RateLimiterService.RateLimitResult emailResult = rateLimiterService.checkEmailLimit(email, path);
                if (!emailResult.allowed()) {
                    writeRateLimitResponse(response, path, emailResult.retryAfterSeconds(), "Rate limit exceeded for account. Please retry after " + emailResult.retryAfterSeconds() + " seconds.");
                    return;
                }
            }
        }

        filterChain.doFilter(wrappedRequest, response);
    }

    private String extractEmailFromBody(byte[] body) {
        if (body == null || body.length == 0) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(body);
            JsonNode emailNode = node.get("email");
            if (emailNode != null && emailNode.isTextual()) {
                return emailNode.asText();
            }
        } catch (Exception ignored) {
            // Malformed body will be caught by Spring's deserializer
        }
        return null;
    }

    private void writeRateLimitResponse(HttpServletResponse response, String path, long retryAfterSeconds, String message) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        ErrorResponse errorResponse = ErrorResponse.builder()
                .timestamp(OffsetDateTime.now(ZoneOffset.UTC))
                .status(HttpStatus.TOO_MANY_REQUESTS.value())
                .error(HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase())
                .message(message)
                .path(path)
                .build();

        response.getWriter().write(objectMapper.writeValueAsString(errorResponse));
    }
}
