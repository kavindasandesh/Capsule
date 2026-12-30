package com.capsule.repository;

import com.capsule.domain.DosageForm;
import com.capsule.domain.Listing;
import com.capsule.domain.ListingStatus;
import com.capsule.domain.QuantityUnit;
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
          AND d.verificationStatus = 'APPROVED'
          AND d.isBlocked = false
          AND l.donor.id != :patientId
          AND c.id = :catalogId
          AND l.dosageForm = :dosageForm
          AND l.quantityUnit = :quantityUnit
          AND l.expiryDate > :minExpiryDate
          AND (l.quantityTotal - l.quantityReserved - l.quantityHandedOver) > 0
    """)
    List<Listing> findCandidateListings(
            @Param("patientId") UUID patientId,
            @Param("catalogId") UUID catalogId,
            @Param("dosageForm") DosageForm dosageForm,
            @Param("quantityUnit") QuantityUnit quantityUnit,
            @Param("minExpiryDate") LocalDate minExpiryDate
    );

    @Query(value = """
        SELECT l FROM Listing l
        JOIN FETCH l.catalog c
        JOIN FETCH l.donor d
        WHERE l.status = 'APPROVED'
          AND d.verificationStatus = 'APPROVED'
          AND d.isBlocked = false
          AND l.expiryDate > :minExpiryDate
          AND (l.quantityTotal - l.quantityReserved - l.quantityHandedOver) > 0
          AND (:catalogId IS NULL OR c.id = :catalogId)
          AND (:category IS NULL OR LOWER(c.category) = :category)
          AND (:dosageForm IS NULL OR l.dosageForm = :dosageForm)
          AND (:district IS NULL OR LOWER(d.district) = :district)
          AND (:queryPattern IS NULL OR LOWER(c.genericName) LIKE :queryPattern OR LOWER(c.displayName) LIKE :queryPattern OR LOWER(c.exampleBrand) LIKE :queryPattern)
    """,
    countQuery = """
        SELECT COUNT(l) FROM Listing l
        JOIN l.catalog c
        JOIN l.donor d
        WHERE l.status = 'APPROVED'
          AND d.verificationStatus = 'APPROVED'
          AND d.isBlocked = false
          AND l.expiryDate > :minExpiryDate
          AND (l.quantityTotal - l.quantityReserved - l.quantityHandedOver) > 0
          AND (:catalogId IS NULL OR c.id = :catalogId)
          AND (:category IS NULL OR LOWER(c.category) = :category)
          AND (:dosageForm IS NULL OR l.dosageForm = :dosageForm)
          AND (:district IS NULL OR LOWER(d.district) = :district)
          AND (:queryPattern IS NULL OR LOWER(c.genericName) LIKE :queryPattern OR LOWER(c.displayName) LIKE :queryPattern OR LOWER(c.exampleBrand) LIKE :queryPattern)
    """)
    Page<Listing> searchAvailableListings(
            @Param("minExpiryDate") LocalDate minExpiryDate,
            @Param("catalogId") UUID catalogId,
            @Param("category") String category,
            @Param("dosageForm") DosageForm dosageForm,
            @Param("district") String district,
            @Param("queryPattern") String queryPattern,
            Pageable pageable
    );

    @Query("""
        SELECT l FROM Listing l
        JOIN FETCH l.catalog c
        JOIN FETCH l.donor d
        WHERE l.id = :id
          AND l.status IN ('APPROVED', 'RESERVED')
          AND d.verificationStatus = 'APPROVED'
          AND d.isBlocked = false
          AND l.expiryDate > :minExpiryDate
    """)
    Optional<Listing> findPublicListingById(
            @Param("id") UUID id,
            @Param("minExpiryDate") LocalDate minExpiryDate
    );

    @Query("SELECT l FROM Listing l WHERE l.donor.id = :donorId AND l.status = 'APPROVED' AND l.quantityReserved = 0")
    List<Listing> findApprovedListingsWithZeroReservedByDonorId(@Param("donorId") UUID donorId);

    @Query("""
        SELECT l FROM Listing l
        WHERE l.expiryDate <= :today
          AND l.status IN ('PENDING', 'APPROVED', 'RESERVED')
        ORDER BY l.createdAt ASC
    """)
    Page<Listing> findExpiredPendingOrApprovedListings(@Param("today") LocalDate today, Pageable pageable);
}
