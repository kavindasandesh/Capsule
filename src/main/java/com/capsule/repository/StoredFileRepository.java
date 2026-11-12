package com.capsule.repository;

import com.capsule.domain.StoredFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface StoredFileRepository extends JpaRepository<StoredFile, UUID> {

    List<StoredFile> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    /**
     * Check if a file is already attached to a prescription (via prescription_files).
     */
    @Query(value = "SELECT COUNT(*) > 0 FROM prescription_files WHERE file_id = :fileId", nativeQuery = true)
    boolean isAttachedToPrescription(UUID fileId);
}
