package com.capsule.repository;

import com.capsule.domain.Claim;
import com.capsule.domain.ClaimStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ClaimRepository extends JpaRepository<Claim, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Claim c WHERE c.id = :id")
    Optional<Claim> findByIdWithPessimisticLock(@Param("id") UUID id);

    Page<Claim> findByPatientIdOrderByCreatedAtDesc(UUID patientId, Pageable pageable);

    @Query("SELECT c FROM Claim c WHERE c.listing.donor.id = :donorId ORDER BY c.createdAt DESC")
    Page<Claim> findByListingDonorIdOrderByCreatedAtDesc(@Param("donorId") UUID donorId, Pageable pageable);

    @Query("""
        SELECT c FROM Claim c
        JOIN c.listing l
        JOIN c.prescriptionItem pi
        JOIN pi.prescription p
        WHERE l.donor.id = :donorId
          AND c.status NOT IN ('ADMIN_REJECTED', 'CANCELLED')
        ORDER BY p.urgent DESC, c.createdAt ASC
    """)
    Page<Claim> findDonorRequestsUrgentFirst(@Param("donorId") UUID donorId, Pageable pageable);

    @Query("""
        SELECT c FROM Claim c
        JOIN c.prescriptionItem pi
        JOIN pi.prescription p
        WHERE c.status = 'REQUESTED'
        ORDER BY p.urgent DESC, c.createdAt ASC
    """)
    Page<Claim> findPendingClaimsUrgentFirst(Pageable pageable);

    @Query("""
        SELECT c FROM Claim c
        JOIN c.prescriptionItem pi
        JOIN pi.prescription p
        WHERE (:status IS NULL OR c.status = :status)
          AND (:urgent IS NULL OR p.urgent = :urgent)
        ORDER BY p.urgent DESC, c.createdAt ASC
    """)
    Page<Claim> findAdminClaimsFilterable(
            @Param("status") ClaimStatus status,
            @Param("urgent") Boolean urgent,
            Pageable pageable
    );

    @Query("""
        SELECT c FROM Claim c
        WHERE c.status = 'REQUESTED'
          AND c.createdAt < :cutoff
        ORDER BY c.createdAt ASC
    """)
    Page<Claim> findStaleRequestedClaims(@Param("cutoff") Instant cutoff, Pageable pageable);

    @Query("""
        SELECT c FROM Claim c
        WHERE c.listing.id = :listingId
          AND c.status IN ('ADMIN_APPROVED', 'HANDOVER_ARRANGED')
        ORDER BY c.createdAt ASC
    """)
    List<Claim> findActiveReservedClaimsByListingId(@Param("listingId") UUID listingId);

    Page<Claim> findByStatusOrderByCreatedAtDesc(ClaimStatus status, Pageable pageable);

    boolean existsByPrescriptionItemIdAndListingIdAndStatusIn(
            UUID prescriptionItemId,
            UUID listingId,
            Collection<ClaimStatus> statuses
    );

    @Query("""
        SELECT COALESCE(SUM(c.quantityRequested), 0) FROM Claim c
        WHERE c.prescriptionItem.id = :itemId
          AND c.status IN :countingStatuses
    """)
    int sumClaimedQuantityByPrescriptionItem(
            @Param("itemId") UUID itemId,
            @Param("countingStatuses") Collection<ClaimStatus> countingStatuses
    );

    @Query("""
        SELECT COALESCE(SUM(c.quantityRequested), 0) FROM Claim c
        WHERE c.prescriptionItem.id = :itemId
          AND c.id != :claimId
          AND c.status IN :countingStatuses
    """)
    int sumClaimedQuantityByPrescriptionItemExcludingClaim(
            @Param("itemId") UUID itemId,
            @Param("claimId") UUID claimId,
            @Param("countingStatuses") Collection<ClaimStatus> countingStatuses
    );

    List<Claim> findByListingId(UUID listingId);

    @Query("SELECT c FROM Claim c WHERE c.prescriptionItem.prescription.id = :prescriptionId")
    List<Claim> findByPrescriptionId(@Param("prescriptionId") UUID prescriptionId);

    @Query("SELECT c FROM Claim c WHERE c.listing.id = :listingId AND c.status = 'REQUESTED'")
    List<Claim> findRequestedClaimsByListingId(@Param("listingId") UUID listingId);

    @Query("SELECT c FROM Claim c WHERE c.patient.id = :userId OR c.listing.donor.id = :userId")
    List<Claim> findAllByUserIdAsPatientOrDonor(@Param("userId") UUID userId);
}
