package com.capsule.security;

import com.capsule.config.ProductionProfileValidator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.env.MockEnvironment;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductionProfileValidationTest {

    private final String validSecret = "a-very-long-unique-production-secret-key-32-chars!!";
    private final String validKey = Base64.getEncoder().encodeToString(new byte[32]);
    private final String validCors = "https://app.capsule.lk,https://admin.capsule.lk";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(ProductionProfileValidator.class);

    @Test
    @DisplayName("Prod validator rejects startup when JWT secret is less than 32 bytes or default/example")
    void shouldRejectWeakOrExampleJwtSecret() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        // 1. Short secret
        ProductionProfileValidator v1 = new ProductionProfileValidator(env);
        setField(v1, "jwtSecret", "too-short");
        setField(v1, "fileEncryptionKey", validKey);
        setField(v1, "corsOrigins", validCors);
        assertThatThrownBy(v1::validateProductionConfiguration)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT secret must be at least 32 bytes");

        // 2. Prohibited default secret
        ProductionProfileValidator v2 = new ProductionProfileValidator(env);
        setField(v2, "jwtSecret", "capsule-super-secure-jwt-secret-key-32-bytes-long-min!");
        setField(v2, "fileEncryptionKey", validKey);
        setField(v2, "corsOrigins", validCors);
        assertThatThrownBy(v2::validateProductionConfiguration)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Prohibited default/example JWT secret");
    }

    @Test
    @DisplayName("Prod validator rejects startup when file encryption key is missing or invalid")
    void shouldRejectMissingOrInvalidFileEncryptionKey() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        // 1. Missing key
        ProductionProfileValidator v1 = new ProductionProfileValidator(env);
        setField(v1, "jwtSecret", validSecret);
        setField(v1, "fileEncryptionKey", "");
        setField(v1, "corsOrigins", validCors);
        assertThatThrownBy(v1::validateProductionConfiguration)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("File encryption key is missing");

        // 2. Invalid Base64
        ProductionProfileValidator v2 = new ProductionProfileValidator(env);
        setField(v2, "jwtSecret", validSecret);
        setField(v2, "fileEncryptionKey", "not-valid-base64!!!");
        setField(v2, "corsOrigins", validCors);
        assertThatThrownBy(v2::validateProductionConfiguration)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("File encryption key must be valid Base64");

        // 3. Wrong key length (e.g. 10 bytes)
        ProductionProfileValidator v3 = new ProductionProfileValidator(env);
        setField(v3, "jwtSecret", validSecret);
        setField(v3, "fileEncryptionKey", Base64.getEncoder().encodeToString(new byte[10]));
        setField(v3, "corsOrigins", validCors);
        assertThatThrownBy(v3::validateProductionConfiguration)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("File encryption key must be 128, 192, or 256 bits");
    }

    @Test
    @DisplayName("Prod validator rejects startup when CORS origins is empty or contains wildcard '*'")
    void shouldRejectEmptyOrWildcardCors() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        // 1. Empty CORS
        ProductionProfileValidator v1 = new ProductionProfileValidator(env);
        setField(v1, "jwtSecret", validSecret);
        setField(v1, "fileEncryptionKey", validKey);
        setField(v1, "corsOrigins", "");
        assertThatThrownBy(v1::validateProductionConfiguration)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CORS allowed origins cannot be empty");

        // 2. Wildcard CORS
        ProductionProfileValidator v2 = new ProductionProfileValidator(env);
        setField(v2, "jwtSecret", validSecret);
        setField(v2, "fileEncryptionKey", validKey);
        setField(v2, "corsOrigins", "https://app.capsule.lk, *");
        assertThatThrownBy(v2::validateProductionConfiguration)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CORS allowed origins cannot contain wildcard '*'");
    }

    @Test
    @DisplayName("Prod validator succeeds when all production configurations are valid")
    void shouldSucceedWhenAllProdConfigValid() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        ProductionProfileValidator v = new ProductionProfileValidator(env);
        setField(v, "jwtSecret", validSecret);
        setField(v, "fileEncryptionKey", validKey);
        setField(v, "corsOrigins", validCors);

        // Does not throw
        v.validateProductionConfiguration();
    }

    @Test
    @DisplayName("ApplicationContextRunner: context fails to start when JWT secret is less than 32 bytes")
    void shouldFailStartupForShortJwtSecret() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "capsule.security.jwt.secret=too-short",
                        "capsule.security.file-encryption-key=" + validKey,
                        "capsule.cors.allowed-origins=" + validCors
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("Production startup failed: JWT secret must be at least 32 bytes long in production.");
                });
    }

    @Test
    @DisplayName("ApplicationContextRunner: context fails to start when JWT secret is default/example secret")
    void shouldFailStartupForExampleJwtSecret() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "capsule.security.jwt.secret=capsule-super-secure-jwt-secret-key-32-bytes-long-min!",
                        "capsule.security.file-encryption-key=" + validKey,
                        "capsule.cors.allowed-origins=" + validCors
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("Prohibited default/example JWT secret");
                });
    }

    @Test
    @DisplayName("ApplicationContextRunner: context fails to start when file encryption key is missing")
    void shouldFailStartupForMissingFileEncryptionKey() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "capsule.security.jwt.secret=" + validSecret,
                        "capsule.security.file-encryption-key=",
                        "capsule.cors.allowed-origins=" + validCors
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("File encryption key is missing");
                });
    }

    @Test
    @DisplayName("ApplicationContextRunner: context fails to start when file encryption key is invalid Base64")
    void shouldFailStartupForInvalidBase64FileEncryptionKey() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "capsule.security.jwt.secret=" + validSecret,
                        "capsule.security.file-encryption-key=not-valid-base64!!!",
                        "capsule.cors.allowed-origins=" + validCors
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("Production startup failed: File encryption key must be valid Base64.");
                });
    }

    @Test
    @DisplayName("ApplicationContextRunner: context fails to start when file encryption key has invalid length")
    void shouldFailStartupForInvalidLengthFileEncryptionKey() {
        String invalidLengthKey = Base64.getEncoder().encodeToString(new byte[10]);
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "capsule.security.jwt.secret=" + validSecret,
                        "capsule.security.file-encryption-key=" + invalidLengthKey,
                        "capsule.cors.allowed-origins=" + validCors
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("Production startup failed: File encryption key must be 128, 192, or 256 bits.");
                });
    }

    @Test
    @DisplayName("ApplicationContextRunner: context fails to start when CORS allowed-origins is empty")
    void shouldFailStartupForEmptyCors() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "capsule.security.jwt.secret=" + validSecret,
                        "capsule.security.file-encryption-key=" + validKey,
                        "capsule.cors.allowed-origins="
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("Production startup failed: CORS allowed origins cannot be empty in production.");
                });
    }

    @Test
    @DisplayName("ApplicationContextRunner: context fails to start when CORS allowed-origins contains wildcard '*'")
    void shouldFailStartupForWildcardCors() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "capsule.security.jwt.secret=" + validSecret,
                        "capsule.security.file-encryption-key=" + validKey,
                        "capsule.cors.allowed-origins=https://app.capsule.lk, *"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("Production startup failed: CORS allowed origins cannot contain wildcard '*' in production.");
                });
    }

    @Test
    @DisplayName("ApplicationContextRunner: context starts successfully when all production configurations are valid")
    void shouldStartSuccessfullyWithValidProdConfig() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "capsule.security.jwt.secret=" + validSecret,
                        "capsule.security.file-encryption-key=" + validKey,
                        "capsule.cors.allowed-origins=" + validCors
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(ProductionProfileValidator.class);
                });
    }

    private void setField(Object target, String fieldName, Object value) {
        try {
            var field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            field.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
