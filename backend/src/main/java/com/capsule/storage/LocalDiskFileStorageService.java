package com.capsule.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

/**
 * Local-disk AES-256-GCM encrypted file storage implementation.
 *
 * <ul>
 *   <li>Key from env {@code CAPSULE_FILE_ENCRYPTION_KEY} (Base64, exactly 32 bytes)</li>
 *   <li>Random 12-byte IV per file</li>
 *   <li>File UUID used as GCM associated data (AAD)</li>
 *   <li>Storage key is a random UUID — the original filename is never used in a path</li>
 *   <li>Storage directory configurable via {@code capsule.storage.path}</li>
 * </ul>
 */
@Slf4j
@Service
public class LocalDiskFileStorageService implements FileStorageService {

    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final int IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private final SecretKey secretKey;
    private final Path storageRoot;
    private final SecureRandom secureRandom = new SecureRandom();

    public LocalDiskFileStorageService(
            @Value("${capsule.security.file-encryption-key}") String base64Key,
            @Value("${capsule.storage.path}") String storagePath) {
        byte[] keyBytes = Base64.getDecoder().decode(base64Key);
        if (keyBytes.length != 32) {
            throw new IllegalStateException(
                    "CAPSULE_FILE_ENCRYPTION_KEY must decode to exactly 32 bytes (256 bits). " +
                    "Current length: " + keyBytes.length + " bytes.");
        }
        this.secretKey = new SecretKeySpec(keyBytes, "AES");

        this.storageRoot = Paths.get(storagePath).toAbsolutePath().normalize();
        try {
            Files.createDirectories(storageRoot);
            log.info("File storage initialised at: {}", storageRoot);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create storage directory: " + storageRoot, e);
        }
    }

    @Override
    public StorageResult store(UUID fileId, InputStream inputStream, long contentLength) {
        byte[] iv = new byte[IV_LENGTH_BYTES];
        secureRandom.nextBytes(iv);

        String storageKey = UUID.randomUUID().toString();
        Path destination = resolveStoragePath(storageKey);

        try {
            Files.createDirectories(destination.getParent());
            byte[] plaintext = inputStream.readAllBytes();
            byte[] ciphertext = encrypt(plaintext, iv, fileId);
            Files.write(destination, ciphertext);
            log.debug("Stored encrypted file at {} ({} bytes plaintext)", storageKey, plaintext.length);
            return new StorageResult(storageKey, iv);
        } catch (Exception e) {
            throw new StorageException("Failed to store file", e);
        }
    }

    @Override
    public byte[] load(String storageKey, UUID fileId, byte[] iv) {
        Path filePath = resolveStoragePath(storageKey);
        if (!Files.exists(filePath)) {
            throw new StorageException("File not found in storage: " + storageKey);
        }
        try {
            byte[] ciphertext = Files.readAllBytes(filePath);
            return decrypt(ciphertext, iv, fileId);
        } catch (StorageException e) {
            throw e;
        } catch (Exception e) {
            throw new StorageException("Failed to load or decrypt file", e);
        }
    }

    @Override
    public void delete(String storageKey) {
        Path filePath = resolveStoragePath(storageKey);
        try {
            Files.deleteIfExists(filePath);
            log.debug("Deleted file from storage: {}", storageKey);
        } catch (IOException e) {
            log.warn("Failed to delete file from storage: {}", storageKey, e);
        }
    }

    // ── Internal helpers ──────────────────────────────────────────────────────

    private byte[] encrypt(byte[] plaintext, byte[] iv, UUID fileId) throws Exception {
        Cipher cipher = Cipher.getInstance(CIPHER);
        GCMParameterSpec params = new GCMParameterSpec(GCM_TAG_BITS, iv);
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, params);
        cipher.updateAAD(fileId.toString().getBytes());
        return cipher.doFinal(plaintext);
    }

    private byte[] decrypt(byte[] ciphertext, byte[] iv, UUID fileId) throws Exception {
        Cipher cipher = Cipher.getInstance(CIPHER);
        GCMParameterSpec params = new GCMParameterSpec(GCM_TAG_BITS, iv);
        cipher.init(Cipher.DECRYPT_MODE, secretKey, params);
        cipher.updateAAD(fileId.toString().getBytes());
        return cipher.doFinal(ciphertext);
    }

    /**
     * Resolve a stable, sandboxed path: storageRoot / first2chars / storageKey.
     * Never uses user-supplied input in the path.
     */
    private Path resolveStoragePath(String storageKey) {
        // storageKey is always a UUID we generated — no sanitization needed
        // But we double-check it doesn't escape the storage root
        Path resolved = storageRoot.resolve(storageKey.substring(0, 2)).resolve(storageKey).normalize();
        if (!resolved.startsWith(storageRoot)) {
            throw new StorageException("Path traversal attempt detected for key: " + storageKey);
        }
        return resolved;
    }
}
