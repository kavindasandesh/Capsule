package com.capsule.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProductionProfileValidator implements SmartInitializingSingleton {

    private static final Set<String> FORBIDDEN_JWT_SECRETS = Set.of(
            "capsule-super-secure-jwt-secret-key-32-bytes-long-min!",
            "secret",
            "changeme",
            "password",
            "12345678901234567890123456789012",
            "your-256-bit-secret-your-256-bit-secret",
            "default-secret-change-in-production-now!"
    );

    private static final Set<String> FORBIDDEN_ADMIN_PASSWORDS = Set.of(
            "AdminDefaultPass!",
            "AdminDevPass123!",
            "AdminDemoPass123!",
            "admin123",
            "Admin123!",
            "AdminProd123!",
            "password",
            "changeme"
    );

    private static final Set<String> FORBIDDEN_FILE_ENCRYPTION_KEYS = Set.of(
            "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
    );

    private static final Set<String> FORBIDDEN_DB_PASSWORDS = Set.of(
            "capsule_pass",
            "postgres",
            "password",
            "root"
    );

    private final Environment environment;

    @Value("${capsule.security.jwt.secret:}")
    private String jwtSecret;

    @Value("${capsule.security.file-encryption-key:}")
    private String fileEncryptionKey;

    @Value("${capsule.cors.allowed-origins:}")
    private String corsOrigins;

    @Value("${admin.password:}")
    private String adminPassword;

    @Value("${spring.datasource.password:}")
    private String datasourcePassword;

    @Value("${capsule.rate-limit.enabled:true}")
    private boolean rateLimitEnabled;

    @Override
    public void afterSingletonsInstantiated() {
        List<String> activeProfiles = Arrays.asList(environment.getActiveProfiles());
        if (activeProfiles.contains("prod")) {
            validateProductionConfiguration();
        }
    }

    public void validateProductionConfiguration() {
        // 1. JWT secret must be at least 32 bytes and not a default/example value
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("Production startup failed: JWT secret must be at least 32 bytes long in production.");
        }
        if (FORBIDDEN_JWT_SECRETS.contains(jwtSecret.trim())) {
            throw new IllegalStateException("Production startup failed: Prohibited default/example JWT secret detected in production.");
        }

        // 2. File encryption key must be present, valid Base64, 256-bit (32 bytes), and not a default/example value
        if (fileEncryptionKey == null || fileEncryptionKey.isBlank()) {
            throw new IllegalStateException("Production startup failed: File encryption key is missing in production.");
        }
        if (FORBIDDEN_FILE_ENCRYPTION_KEYS.contains(fileEncryptionKey.trim())) {
            throw new IllegalStateException("Production startup failed: Prohibited default/example file encryption key detected in production.");
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(fileEncryptionKey.trim());
            if (decoded.length != 32) {
                throw new IllegalStateException("Production startup failed: File encryption key must be 256 bits (32 bytes) for AES-256-GCM.");
            }
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Production startup failed: File encryption key must be valid Base64.", e);
        }

        // 3. CORS origins must not be empty or contain wildcard '*'
        if (corsOrigins == null || corsOrigins.isBlank()) {
            throw new IllegalStateException("Production startup failed: CORS allowed origins cannot be empty in production.");
        }
        if (corsOrigins.contains("*")) {
            throw new IllegalStateException("Production startup failed: CORS allowed origins cannot contain wildcard '*' in production.");
        }

        // 4. Admin password must be present, at least 12 characters, and not in forbidden example passwords
        if (adminPassword == null || adminPassword.isBlank()) {
            throw new IllegalStateException("Production startup failed: Admin password is missing in production.");
        }
        if (adminPassword.length() < 12) {
            throw new IllegalStateException("Production startup failed: Admin password must be at least 12 characters long in production.");
        }
        if (FORBIDDEN_ADMIN_PASSWORDS.contains(adminPassword.trim())) {
            throw new IllegalStateException("Production startup failed: Prohibited default/example admin password detected in production.");
        }

        // 5. Database password must not be an example value
        if (datasourcePassword != null && FORBIDDEN_DB_PASSWORDS.contains(datasourcePassword.trim())) {
            throw new IllegalStateException("Production startup failed: Prohibited default/example database password detected in production.");
        }

        // 6. Rate limiting must be enabled in production
        if (!rateLimitEnabled) {
            throw new IllegalStateException("Production startup failed: Rate limiting must be enabled in production (capsule.rate-limit.enabled cannot be false).");
        }

        log.info("Production security configuration validated successfully.");
    }
}
