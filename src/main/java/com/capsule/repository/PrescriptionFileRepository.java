package com.capsule.repository;

import com.capsule.domain.PrescriptionFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface PrescriptionFileRepository extends JpaRepository<PrescriptionFile, UUID> {

    Optional<PrescriptionFile> findByFileId(UUID fileId);

    boolean existsByPrescriptionIdAndFileId(UUID prescriptionId, UUID fileId);
}
