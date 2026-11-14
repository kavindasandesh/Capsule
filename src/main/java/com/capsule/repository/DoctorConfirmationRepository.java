package com.capsule.repository;

import com.capsule.domain.DoctorConfirmation;
import com.capsule.domain.DoctorConfirmationStatus;
import com.capsule.domain.DoctorConfirmationTargetType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DoctorConfirmationRepository extends JpaRepository<DoctorConfirmation, UUID> {

    Page<DoctorConfirmation> findByDoctorId(UUID doctorId, Pageable pageable);

    Page<DoctorConfirmation> findByDoctorIdAndStatus(UUID doctorId, DoctorConfirmationStatus status, Pageable pageable);

    Optional<DoctorConfirmation> findByIdAndDoctorId(UUID id, UUID doctorId);

    List<DoctorConfirmation> findByTargetTypeAndTargetId(DoctorConfirmationTargetType targetType, UUID targetId);

    boolean existsByTargetTypeAndTargetIdAndStatus(DoctorConfirmationTargetType targetType, UUID targetId, DoctorConfirmationStatus status);

    boolean existsByTargetTypeAndTargetIdAndDoctorIdAndStatus(
            DoctorConfirmationTargetType targetType,
            UUID targetId,
            UUID doctorId,
            DoctorConfirmationStatus status
    );
}
