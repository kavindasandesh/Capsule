package com.capsule.repository;

import com.capsule.domain.Claim;
import com.capsule.domain.ClaimStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface ClaimRepository extends JpaRepository<Claim, UUID> {

    Page<Claim> findByPatientIdOrderByCreatedAtDesc(UUID patientId, Pageable pageable);

    @Query("SELECT c FROM Claim c WHERE c.listing.donor.id = :donorId ORDER BY c.createdAt DESC")
    Page<Claim> findByListingDonorIdOrderByCreatedAtDesc(@Param("donorId") UUID donorId, Pageable pageable);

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

    List<Claim> findByListingId(UUID listingId);
}
