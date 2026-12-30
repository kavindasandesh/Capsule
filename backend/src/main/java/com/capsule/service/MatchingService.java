package com.capsule.service;

import com.capsule.domain.*;
import com.capsule.dto.MatchedListingResponse;
import com.capsule.dto.PageResponse;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.ClaimRepository;
import com.capsule.repository.ListingPhotoRepository;
import com.capsule.repository.ListingRepository;
import com.capsule.repository.PrescriptionItemRepository;
import com.capsule.repository.PrescriptionRepository;
import com.capsule.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class MatchingService {

    @Value("${capsule.listing.handover-buffer-days:${capsule.matching.handover-buffer-days:14}}")
    private int handoverBufferDays;

    private final ListingRepository listingRepository;
    private final ListingPhotoRepository listingPhotoRepository;
    private final PrescriptionItemRepository prescriptionItemRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final ClaimRepository claimRepository;
    private final UserRepository userRepository;

    public static final List<ClaimStatus> COUNTING_STATUSES = List.of(
            ClaimStatus.REQUESTED,
            ClaimStatus.ADMIN_APPROVED,
            ClaimStatus.HANDOVER_ARRANGED,
            ClaimStatus.COMPLETED,
            ClaimStatus.ISSUE_REPORTED
    );

    @Transactional(readOnly = true)
    public List<MatchedListingResponse> findMatchesForPrescriptionItem(UUID prescriptionId, UUID itemId, UUID patientId) {
        User patient = userRepository.findById(patientId)
                .orElseThrow(() -> new ResourceNotFoundException("Patient not found: " + patientId));

        if (patient.isBlocked() || patient.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new ResourceNotFoundException("Approved patient account required");
        }

        Prescription prescription = prescriptionRepository.findById(prescriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found: " + prescriptionId));

        if (!prescription.getPatientId().equals(patientId)) {
            throw new ResourceNotFoundException("Prescription not found: " + prescriptionId);
        }

        if (!"APPROVED".equalsIgnoreCase(prescription.getStatus())) {
            throw new ResourceNotFoundException("Prescription is not APPROVED: " + prescription.getStatus());
        }

        if (prescription.getValidUntil().isBefore(LocalDate.now())) {
            throw new ResourceNotFoundException("Prescription has expired on: " + prescription.getValidUntil());
        }

        PrescriptionItem item = prescriptionItemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Prescription item not found: " + itemId));

        if (!item.getPrescription().getId().equals(prescriptionId)) {
            throw new ResourceNotFoundException("Prescription item not found: " + itemId);
        }

        int alreadyClaimed = claimRepository.sumClaimedQuantityByPrescriptionItem(itemId, COUNTING_STATUSES);
        int remainingNeeded = item.getQuantity() - alreadyClaimed;
        if (remainingNeeded <= 0) {
            log.info("Prescription item {} is already fully claimed (prescribed={}, claimed={})",
                    itemId, item.getQuantity(), alreadyClaimed);
            return Collections.emptyList();
        }

        LocalDate minExpiryDate = LocalDate.now().plusDays(handoverBufferDays);

        List<Listing> candidates = listingRepository.findCandidateListings(
                patientId,
                item.getCatalogId(),
                item.getDosageForm(),
                item.getQuantityUnit(),
                minExpiryDate
        );

        List<MatchedListingResponse> matchedResponses = new ArrayList<>();

        Double patientLat = patient.getLatitude() != null ? patient.getLatitude().doubleValue() : null;
        Double patientLon = patient.getLongitude() != null ? patient.getLongitude().doubleValue() : null;

        for (Listing listing : candidates) {
            if (!strengthMatches(item, listing)) {
                continue;
            }

            int unreserved = listing.getQuantityAvailable();
            if (unreserved <= 0) {
                continue;
            }

            Double donorLat = listing.getDonor().getLatitude() != null ? listing.getDonor().getLatitude().doubleValue() : null;
            Double donorLon = listing.getDonor().getLongitude() != null ? listing.getDonor().getLongitude().doubleValue() : null;

            Double distanceKm = calculateHaversineDistanceKm(patientLat, patientLon, donorLat, donorLon);
            boolean covers = unreserved >= remainingNeeded;

            List<UUID> photoIds = listingPhotoRepository.findByListingId(listing.getId()).stream()
                    .map(lp -> lp.getFile().getId())
                    .toList();

            String pharmacyName = listing.getDonor().getDonorType() == DonorType.PHARMACY ?
                    listing.getDonor().getPharmacyName() : null;

            MatchedListingResponse response = MatchedListingResponse.builder()
                    .listingId(listing.getId())
                    .catalogId(listing.getCatalog().getId())
                    .catalogCode(listing.getCatalog().getCode())
                    .medicineName(listing.getCatalog().getDisplayName())
                    .handlingClass(listing.getCatalog().getHandlingClass())
                    .dosageForm(listing.getDosageForm())
                    .strengthValue(listing.getStrengthValue())
                    .strengthUnit(listing.getStrengthUnit())
                    .strengthLabel(listing.getStrengthLabel())
                    .quantityAvailable(unreserved)
                    .quantityTotal(listing.getQuantityTotal())
                    .quantityUnit(listing.getQuantityUnit())
                    .batchNumber(listing.getBatchNumber())
                    .expiryDate(listing.getExpiryDate())
                    .listingType(listing.getListingType())
                    .priceNote(listing.getPriceNote())
                    .packagingSealed(listing.isPackagingSealed())
                    .storageNote(listing.getStorageNote())
                    .donorType(listing.getDonor().getDonorType())
                    .donorDistrict(listing.getDonor().getDistrict())
                    .pharmacyName(pharmacyName)
                    .distanceKm(distanceKm)
                    .coversPrescribedQuantity(covers)
                    .photoFileIds(photoIds)
                    .build();

            matchedResponses.add(response);
        }

        // Rank candidates:
        // 1. Coverage first (unreserved quantity covers remaining need)
        // 2. Haversine distance ascending (nulls last)
        // 3. Earliest expiry
        // 4. Deterministic tiebreak by listing id
        matchedResponses.sort(Comparator
                .comparing(MatchedListingResponse::isCoversPrescribedQuantity, Comparator.reverseOrder())
                .thenComparing(MatchedListingResponse::getDistanceKm, Comparator.nullsLast(Double::compareTo))
                .thenComparing(MatchedListingResponse::getExpiryDate)
                .thenComparing(MatchedListingResponse::getListingId));

        return matchedResponses;
    }

    @Transactional(readOnly = true)
    public PageResponse<MatchedListingResponse> searchPublicListings(
            String q, UUID catalogId, String category, DosageForm dosageForm, String district, Pageable pageable) {

        LocalDate minExpiryDate = LocalDate.now().plusDays(handoverBufferDays);
        String queryPattern = (q != null && !q.trim().isBlank()) ? "%" + q.trim().toLowerCase() + "%" : null;
        String normalizedCategory = (category != null && !category.trim().isBlank()) ? category.trim().toLowerCase() : null;
        String normalizedDistrict = (district != null && !district.trim().isBlank()) ? district.trim().toLowerCase() : null;

        Page<Listing> page = listingRepository.searchAvailableListings(
                minExpiryDate, catalogId, normalizedCategory, dosageForm, normalizedDistrict, queryPattern, pageable);

        return PageResponse.of(page.map(this::mapToPublicListingResponse));
    }

    @Transactional(readOnly = true)
    public MatchedListingResponse getPublicListingById(UUID listingId) {
        LocalDate minExpiryDate = LocalDate.now().plusDays(handoverBufferDays);
        Listing listing = listingRepository.findPublicListingById(listingId, minExpiryDate)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found: " + listingId));
        return mapToPublicListingResponse(listing);
    }

    private MatchedListingResponse mapToPublicListingResponse(Listing listing) {
        String pharmacyName = listing.getDonor().getDonorType() == DonorType.PHARMACY ?
                listing.getDonor().getPharmacyName() : null;

        List<UUID> photoIds = listingPhotoRepository.findByListingId(listing.getId()).stream()
                .map(lp -> lp.getFile().getId())
                .toList();

        return MatchedListingResponse.builder()
                .listingId(listing.getId())
                .catalogId(listing.getCatalog().getId())
                .catalogCode(listing.getCatalog().getCode())
                .medicineName(listing.getCatalog().getDisplayName())
                .handlingClass(listing.getCatalog().getHandlingClass())
                .dosageForm(listing.getDosageForm())
                .strengthValue(listing.getStrengthValue())
                .strengthUnit(listing.getStrengthUnit())
                .strengthLabel(listing.getStrengthLabel())
                .quantityAvailable(listing.getQuantityAvailable())
                .quantityTotal(listing.getQuantityTotal())
                .quantityUnit(listing.getQuantityUnit())
                .batchNumber(listing.getBatchNumber())
                .expiryDate(listing.getExpiryDate())
                .listingType(listing.getListingType())
                .priceNote(listing.getPriceNote())
                .packagingSealed(listing.isPackagingSealed())
                .storageNote(listing.getStorageNote())
                .donorType(listing.getDonor().getDonorType())
                .donorDistrict(listing.getDonor().getDistrict())
                .pharmacyName(pharmacyName)
                .photoFileIds(photoIds)
                .build();
    }

    private boolean strengthMatches(PrescriptionItem item, Listing listing) {
        if (listing.getCatalog().isCombination()) {
            if (item.getStrengthLabel() == null || listing.getStrengthLabel() == null) {
                return false;
            }
            return item.getStrengthLabel().trim().equalsIgnoreCase(listing.getStrengthLabel().trim());
        } else {
            if (item.getStrengthValue() == null || listing.getStrengthValue() == null ||
                item.getStrengthUnit() == null || listing.getStrengthUnit() == null) {
                return false;
            }
            return item.getStrengthValue().compareTo(listing.getStrengthValue()) == 0 &&
                   item.getStrengthUnit().trim().equalsIgnoreCase(listing.getStrengthUnit().trim());
        }
    }

    public static Double calculateHaversineDistanceKm(Double lat1, Double lon1, Double lat2, Double lon2) {
        if (lat1 == null || lon1 == null || lat2 == null || lon2 == null) {
            return null;
        }
        final double R = 6371.0; // Earth mean radius in km
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                   Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                   Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return Math.round(R * c * 10.0) / 10.0;
    }
}
