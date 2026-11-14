package com.capsule.repository;

import com.capsule.domain.DosageForm;
import com.capsule.domain.Listing;
import com.capsule.domain.ListingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ListingRepository extends JpaRepository<Listing, UUID> {

    Page<Listing> findByDonorId(UUID donorId, Pageable pageable);

    Page<Listing> findByDonorIdAndStatus(UUID donorId, ListingStatus status, Pageable pageable);

    Page<Listing> findByStatus(ListingStatus status, Pageable pageable);

    @Query("SELECT COUNT(l) > 0 FROM Listing l WHERE l.catalog.id = :catalogId AND l.dosageForm = :dosageForm")
    boolean existsByCatalogIdAndDosageForm(@Param("catalogId") UUID catalogId, @Param("dosageForm") DosageForm dosageForm);

    Optional<Listing> findByIdAndDonorId(UUID id, UUID donorId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Listing l WHERE l.id = :id")
    Optional<Listing> findByIdWithPessimisticLock(@Param("id") UUID id);

    @Query("""
        SELECT l FROM Listing l
        JOIN FETCH l.catalog c
        JOIN FETCH l.donor d
        WHERE l.status = 'APPROVED'
          AND d.isBlocked = false
          AND l.donor.id != :patientId
          AND c.id = :catalogId
          AND l.dosageForm = :dosageForm
          AND l.expiryDate > :minExpiryDate
          AND (l.quantityTotal - l.quantityReserved - l.quantityHandedOver) > 0
    """)
    List<Listing> findCandidateListings(
            @Param("patientId") UUID patientId,
            @Param("catalogId") UUID catalogId,
            @Param("dosageForm") DosageForm dosageForm,
            @Param("minExpiryDate") LocalDate minExpiryDate
    );
}
