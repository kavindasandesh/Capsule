package com.capsule.repository;

import com.capsule.domain.PrescriptionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PrescriptionItemRepository extends JpaRepository<PrescriptionItem, UUID> {

    @Query("SELECT pi FROM PrescriptionItem pi JOIN FETCH pi.prescription WHERE pi.id = :id")
    Optional<PrescriptionItem> findByIdWithPrescription(@Param("id") UUID id);

    List<PrescriptionItem> findByPrescriptionId(UUID prescriptionId);
}
