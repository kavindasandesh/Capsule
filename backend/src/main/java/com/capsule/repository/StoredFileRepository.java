package com.capsule.repository;

import com.capsule.domain.FilePurpose;
import com.capsule.domain.StoredFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface StoredFileRepository extends JpaRepository<StoredFile, UUID> {

    List<StoredFile> findByOwnerId(UUID ownerId);

    List<StoredFile> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    List<StoredFile> findByOwnerIdAndPurpose(UUID ownerId, FilePurpose purpose);

    boolean existsByOwnerIdAndPurpose(UUID ownerId, FilePurpose purpose);

    long countByOwnerIdAndCreatedAtGreaterThanEqual(UUID ownerId, java.time.Instant since);

    @Query("SELECT COALESCE(SUM(f.sizeBytes), 0) FROM StoredFile f WHERE f.ownerId = :ownerId")
    long sumSizeBytesByOwnerId(UUID ownerId);

    /**
     * Check if a file is already attached to a prescription (via prescription_files).
     */
    @Query(value = "SELECT COUNT(*) > 0 FROM prescription_files WHERE file_id = :fileId", nativeQuery = true)
    boolean isAttachedToPrescription(UUID fileId);

    @Query("""
        SELECT f FROM StoredFile f
        WHERE f.purpose IN (com.capsule.domain.FilePurpose.PRESCRIPTION, com.capsule.domain.FilePurpose.MEDICINE_PHOTO)
          AND f.createdAt < :cutoff
          AND f.id NOT IN (SELECT pf.fileId FROM PrescriptionFile pf)
          AND f.id NOT IN (SELECT lp.file.id FROM ListingPhoto lp)
        ORDER BY f.createdAt ASC
    """)
    org.springframework.data.domain.Page<StoredFile> findOrphanFiles(
            @org.springframework.data.repository.query.Param("cutoff") java.time.Instant cutoff,
            org.springframework.data.domain.Pageable pageable
    );
}
