package com.capsule.repository;

import com.capsule.domain.ListingPhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ListingPhotoRepository extends JpaRepository<ListingPhoto, UUID> {

    boolean existsByFileId(UUID fileId);

    Optional<ListingPhoto> findByFileId(UUID fileId);

    List<ListingPhoto> findByListingId(UUID listingId);
}
