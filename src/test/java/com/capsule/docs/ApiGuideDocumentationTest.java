package com.capsule.docs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class ApiGuideDocumentationTest {

    private static final Pattern JSON_BLOCK_PATTERN = Pattern.compile("(?ms)```json\\r?\\n(.*?)\\r?\\n```");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");
    private static final Pattern JWT_TOKEN_PATTERN = Pattern.compile("eyJ[a-zA-Z0-9_-]+\\.eyJ[a-zA-Z0-9_-]+\\.[a-zA-Z0-9_-]+");

    private static final Set<String> ALLOWED_EMAIL_DOMAINS = Set.of(
            "demo.capsule.test",
            "capsule.lk"
    );

    private static final Set<String> FORBIDDEN_SECRETS = Set.of(
            "Admin" + "@" + "Capsule2026",
            "Demo" + "SecretPassword2026!",
            "password123",
            "admin123"
    );

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("Every JSON block in docs/API_GUIDE.md parses as valid JSON and contains zero secrets, tokens or unallowed emails")
    void shouldVerifyAllJsonBlocksInApiGuideAreValidAndSafe() throws Exception {
        Path guidePath = Path.of("docs", "API_GUIDE.md");
        assertThat(guidePath)
                .as("docs/API_GUIDE.md must exist")
                .exists();

        String content = Files.readString(guidePath);
        Matcher matcher = JSON_BLOCK_PATTERN.matcher(content);

        List<String> jsonBlocks = new ArrayList<>();
        while (matcher.find()) {
            jsonBlocks.add(matcher.group(1).trim());
        }

        assertThat(jsonBlocks)
                .as("docs/API_GUIDE.md must contain at least one ```json code block")
                .isNotEmpty();

        int blockIndex = 1;
        for (String jsonBlock : jsonBlocks) {
            // 1. Assert valid JSON syntax
            JsonNode root;
            try {
                root = objectMapper.readTree(jsonBlock);
            } catch (Exception e) {
                throw new AssertionError("Block " + blockIndex + " in docs/API_GUIDE.md is invalid JSON: " + e.getMessage() + "\nPayload:\n" + jsonBlock, e);
            }
            assertThat(root)
                    .as("Block " + blockIndex + " parsed to null JsonNode")
                    .isNotNull();

            // 2. Assert no forbidden secrets
            for (String secret : FORBIDDEN_SECRETS) {
                assertThat(jsonBlock)
                        .as("Block " + blockIndex + " contains forbidden secret: " + secret)
                        .doesNotContain(secret);
            }

            // 3. Assert no raw JWT tokens
            Matcher jwtMatcher = JWT_TOKEN_PATTERN.matcher(jsonBlock);
            assertThat(jwtMatcher.find())
                    .as("Block " + blockIndex + " contains a raw JWT token")
                    .isFalse();

            // 4. Assert all emails belong to allowed domains (@demo.capsule.test or @capsule.lk)
            Matcher emailMatcher = EMAIL_PATTERN.matcher(jsonBlock);
            while (emailMatcher.find()) {
                String email = emailMatcher.group();
                String domain = email.substring(email.indexOf('@') + 1).toLowerCase();
                assertThat(ALLOWED_EMAIL_DOMAINS)
                        .as("Block " + blockIndex + " contains email with unallowed domain: " + email)
                        .contains(domain);
            }

            blockIndex++;
        }
    }
}
