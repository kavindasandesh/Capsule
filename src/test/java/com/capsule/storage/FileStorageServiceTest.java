package com.capsule.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileStorageServiceTest {

    private static final String VALID_KEY_BASE64 = "MTIzNDU2Nzg5MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTI="; // 32 bytes

    @TempDir
    Path tempStorageDir;

    private LocalDiskFileStorageService storageService;

    @BeforeEach
    void setUp() {
        storageService = new LocalDiskFileStorageService(VALID_KEY_BASE64, tempStorageDir.toString());
    }

    @Test
    @DisplayName("Encryption round trip succeeds and file on disk is NOT plaintext")
    void shouldEncryptAndDecryptSuccessfully() throws Exception {
        byte[] originalContent = "This is confidential prescription medical data!".getBytes(StandardCharsets.UTF_8);
        UUID fileId = UUID.randomUUID();

        FileStorageService.StorageResult result = storageService.store(
                fileId, new ByteArrayInputStream(originalContent), originalContent.length);

        assertThat(result.storageKey()).isNotNull();
        assertThat(result.iv()).hasSize(12);

        // Verify the file on disk exists and does not contain plaintext
        Path storedFile = tempStorageDir.resolve(result.storageKey().substring(0, 2)).resolve(result.storageKey());
        assertThat(Files.exists(storedFile)).isTrue();
        byte[] ciphertextOnDisk = Files.readAllBytes(storedFile);
        assertThat(ciphertextOnDisk).isNotEqualTo(originalContent);
        assertThat(new String(ciphertextOnDisk, StandardCharsets.UTF_8)).doesNotContain("confidential prescription");

        // Decrypt and verify
        byte[] decrypted = storageService.load(result.storageKey(), fileId, result.iv());
        assertThat(decrypted).isEqualTo(originalContent);
    }

    @Test
    @DisplayName("Different files get different random 12-byte IVs")
    void shouldGenerateDifferentIvsPerFile() {
        byte[] content = "test content".getBytes(StandardCharsets.UTF_8);

        FileStorageService.StorageResult res1 = storageService.store(
                UUID.randomUUID(), new ByteArrayInputStream(content), content.length);
        FileStorageService.StorageResult res2 = storageService.store(
                UUID.randomUUID(), new ByteArrayInputStream(content), content.length);

        assertThat(res1.iv()).hasSize(12);
        assertThat(res2.iv()).hasSize(12);
        assertThat(Arrays.equals(res1.iv(), res2.iv())).isFalse();
    }

    @Test
    @DisplayName("Tampered ciphertext fails to decrypt (GCM authentication tag check)")
    void shouldFailDecryptionWhenCiphertextTampered() throws Exception {
        byte[] originalContent = "Secure payload".getBytes(StandardCharsets.UTF_8);
        UUID fileId = UUID.randomUUID();

        FileStorageService.StorageResult result = storageService.store(
                fileId, new ByteArrayInputStream(originalContent), originalContent.length);

        Path storedFile = tempStorageDir.resolve(result.storageKey().substring(0, 2)).resolve(result.storageKey());
        byte[] ciphertext = Files.readAllBytes(storedFile);
        ciphertext[0] ^= 0x5A; // tamper byte
        Files.write(storedFile, ciphertext);

        assertThatThrownBy(() -> storageService.load(result.storageKey(), fileId, result.iv()))
                .isInstanceOf(StorageException.class);
    }

    @Test
    @DisplayName("Wrong associated data (fileId) fails to decrypt")
    void shouldFailDecryptionWhenAadMismatched() {
        byte[] originalContent = "Secure payload".getBytes(StandardCharsets.UTF_8);
        UUID fileId = UUID.randomUUID();

        FileStorageService.StorageResult result = storageService.store(
                fileId, new ByteArrayInputStream(originalContent), originalContent.length);

        UUID wrongFileId = UUID.randomUUID();
        assertThatThrownBy(() -> storageService.load(result.storageKey(), wrongFileId, result.iv()))
                .isInstanceOf(StorageException.class);
    }

    @Test
    @DisplayName("Startup fails when key is missing or shorter/longer than 32 bytes")
    void shouldFailStartupWhenKeyInvalid() {
        // 16 bytes key (too short)
        String shortKey = Base64.getEncoder().encodeToString("1234567890123456".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> new LocalDiskFileStorageService(shortKey, tempStorageDir.toString()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must decode to exactly 32 bytes");

        // 33 bytes key (too long)
        String longKey = Base64.getEncoder().encodeToString("123456789012345678901234567890123".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> new LocalDiskFileStorageService(longKey, tempStorageDir.toString()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must decode to exactly 32 bytes");
    }
}
