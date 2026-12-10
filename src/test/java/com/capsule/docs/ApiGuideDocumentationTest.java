package com.capsule.docs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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

    @Test
    @DisplayName("Every JSON block in docs/API_GUIDE.md equals a file in docs/examples/ and all examples are represented")
    void shouldVerifyEveryJsonBlockEqualsAnExampleFileAndAllExamplesAreInGuide() throws Exception {
        Path guidePath = Path.of("docs", "API_GUIDE.md");
        assertThat(guidePath).exists();
        String content = Files.readString(guidePath);
        Matcher matcher = JSON_BLOCK_PATTERN.matcher(content);

        List<JsonNode> guideJsonNodes = new ArrayList<>();
        while (matcher.find()) {
            String block = matcher.group(1).trim();
            guideJsonNodes.add(objectMapper.readTree(block));
        }

        Path examplesDir = Path.of("docs", "examples");
        assertThat(examplesDir).isDirectory();

        List<Path> exampleFiles;
        try (Stream<Path> stream = Files.list(examplesDir)) {
            exampleFiles = stream.filter(p -> p.toString().endsWith(".json")).sorted().collect(Collectors.toList());
        }
        assertThat(exampleFiles).isNotEmpty();

        Map<String, JsonNode> exampleNodes = new HashMap<>();
        for (Path exFile : exampleFiles) {
            String exContent = Files.readString(exFile);
            exampleNodes.put(exFile.getFileName().toString(), objectMapper.readTree(exContent));
        }

        // 1. Every JSON block in docs/API_GUIDE.md equals at least one file in docs/examples/
        for (int i = 0; i < guideJsonNodes.size(); i++) {
            JsonNode guideNode = guideJsonNodes.get(i);
            boolean matchFound = exampleNodes.values().stream().anyMatch(exNode -> exNode.equals(guideNode));
            assertThat(matchFound)
                    .as("JSON block index %d in docs/API_GUIDE.md does not match any file in docs/examples/", i)
                    .isTrue();
        }

        // 2. Every file in docs/examples/ equals at least one JSON block in docs/API_GUIDE.md
        for (Map.Entry<String, JsonNode> entry : exampleNodes.entrySet()) {
            boolean inGuide = guideJsonNodes.stream().anyMatch(guideNode -> guideNode.equals(entry.getValue()));
            assertThat(inGuide)
                    .as("Example file %s is not embedded in docs/API_GUIDE.md", entry.getKey())
                    .isTrue();
        }

        // 3. Assert no file in docs/examples contains DEMO_PASSWORD or ADMIN_PASSWORD when set
        String demoPassword = System.getenv("DEMO_PASSWORD");
        String adminPassword = System.getenv("ADMIN_PASSWORD");
        if ((demoPassword == null || adminPassword == null) && Files.exists(Path.of(".env"))) {
            for (String line : Files.readAllLines(Path.of(".env"))) {
                line = line.trim();
                if (line.startsWith("DEMO_PASSWORD=") && demoPassword == null) {
                    demoPassword = line.substring("DEMO_PASSWORD=".length()).trim();
                } else if (line.startsWith("ADMIN_PASSWORD=") && adminPassword == null) {
                    adminPassword = line.substring("ADMIN_PASSWORD=".length()).trim();
                }
            }
        }
        for (Path exFile : exampleFiles) {
            String rawContent = Files.readString(exFile);
            if (demoPassword != null && !demoPassword.isBlank()) {
                assertThat(rawContent)
                        .as("File %s must not contain the DEMO_PASSWORD value", exFile.getFileName())
                        .doesNotContain(demoPassword);
            }
            if (adminPassword != null && !adminPassword.isBlank()) {
                assertThat(rawContent)
                        .as("File %s must not contain the ADMIN_PASSWORD value", exFile.getFileName())
                        .doesNotContain(adminPassword);
            }
        }
    }

    @Test
    @DisplayName("Every example in docs/examples/ has top-level fields defined in docs/openapi.json schemas")
    void shouldVerifyExampleTopLevelFieldsExistInOpenApiSpec() throws Exception {
        Path openapiPath = Path.of("docs", "openapi.json");
        assertThat(openapiPath).exists();

        JsonNode openApiRoot = objectMapper.readTree(Files.readString(openapiPath));
        JsonNode schemas = openApiRoot.path("components").path("schemas");
        assertThat(schemas.isObject()).isTrue();

        Set<String> openApiProperties = new HashSet<>();
        Iterator<Map.Entry<String, JsonNode>> schemaFields = schemas.fields();
        while (schemaFields.hasNext()) {
            Map.Entry<String, JsonNode> schemaEntry = schemaFields.next();
            JsonNode properties = schemaEntry.getValue().path("properties");
            if (properties.isObject()) {
                Iterator<String> propNames = properties.fieldNames();
                while (propNames.hasNext()) {
                    openApiProperties.add(propNames.next());
                }
            }
        }
        assertThat(openApiProperties).isNotEmpty();

        Path examplesDir = Path.of("docs", "examples");
        List<Path> exampleFiles;
        try (Stream<Path> stream = Files.list(examplesDir)) {
            exampleFiles = stream.filter(p -> p.toString().endsWith(".json")).sorted().collect(Collectors.toList());
        }

        for (Path exFile : exampleFiles) {
            JsonNode root = objectMapper.readTree(Files.readString(exFile));
            List<JsonNode> objectsToCheck = new ArrayList<>();
            if (root.isObject()) {
                objectsToCheck.add(root);
            } else if (root.isArray()) {
                for (JsonNode item : root) {
                    if (item.isObject()) {
                        objectsToCheck.add(item);
                    }
                }
            }

            for (JsonNode obj : objectsToCheck) {
                Iterator<String> fieldNames = obj.fieldNames();
                while (fieldNames.hasNext()) {
                    String fieldName = fieldNames.next();
                    assertThat(openApiProperties)
                            .as("Top-level field '%s' in example file %s does not exist in any docs/openapi.json schema",
                                    fieldName, exFile.getFileName())
                            .contains(fieldName);
                }
            }
        }
    }
}
