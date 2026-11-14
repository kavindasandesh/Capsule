package com.capsule.repository;

import com.capsule.domain.Prescription;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface PrescriptionRepository extends JpaRepository<Prescription, UUID> {

    Page<Prescription> findByPatientIdOrderByCreatedAtDesc(UUID patientId, Pageable pageable);

    Optional<Prescription> findByIdAndPatientId(UUID id, UUID patientId);

    Page<Prescription> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);
}
