package com.capsule.storage;

import java.io.InputStream;
import java.util.UUID;

/**
 * Abstraction for encrypted file storage.
 * Local-disk implementation in v1; cloud-ready interface for future migration.
 */
public interface FileStorageService {

    /**
     * Store an encrypted file and return the storage key.
     * @param fileId       The database UUID of the stored_files row (used as AAD).
     * @param inputStream  The raw plaintext bytes from the upload.
     * @param contentLength The number of bytes.
     * @return storage key (random UUID path, never the original filename).
     */
    StorageResult store(UUID fileId, InputStream inputStream, long contentLength);

    /**
     * Load and decrypt a file by its storage key and fileId (AAD).
     * @param storageKey The opaque storage key.
     * @param fileId     The file UUID used as associated data for GCM.
     * @param iv         The 12-byte IV stored in the database.
     * @return Decrypted plaintext bytes.
     */
    byte[] load(String storageKey, UUID fileId, byte[] iv);

    /**
     * Delete a stored file. Used for cleanup only.
     */
    void delete(String storageKey);

    record StorageResult(String storageKey, byte[] iv) {}
}
