package com.capsule.service;

import com.capsule.domain.*;
import com.capsule.dto.CreateListingRequest;
import com.capsule.dto.ListingResponse;
import com.capsule.dto.PageResponse;
import com.capsule.dto.UpdateListingRequest;
import com.capsule.exception.BadRequestException;
import com.capsule.exception.ConflictException;
import com.capsule.exception.ForbiddenException;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ListingService {

    private final ListingRepository listingRepository;
    private final ListingPhotoRepository listingPhotoRepository;
    private final ClaimRepository claimRepository;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final MedicineCatalogRepository catalogRepository;
    private final MedicineCatalogDosageFormRepository dosageFormRepository;
    private final StoredFileRepository storedFileRepository;
    private final StrengthNormalizer strengthNormalizer;
    private final QuantityUnitCompatibilityValidator quantityUnitValidator;
    private final OcrVerificationService ocrVerificationService;

    @Value("${capsule.listing.min-shelf-life-months:6}")
    private int minShelfLifeMonths;

    @Transactional
    public ListingResponse createListing(CreateListingRequest request, UUID currentUserId) {
        User donor = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + currentUserId));

        if (donor.isBlocked()) {
            throw new ForbiddenException("Account is blocked");
        }
        if (donor.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new ForbiddenException("Only verified accounts can create medicine listings");
        }

        boolean isPharmacy = donor.getRole() == UserRole.DONOR && donor.getDonorType() == DonorType.PHARMACY;
        boolean isIndividualDonor = donor.getRole() == UserRole.DONOR && donor.getDonorType() == DonorType.INDIVIDUAL;
        boolean isPatient = donor.getRole() == UserRole.PATIENT;

        if (!isPharmacy && !isIndividualDonor && !isPatient) {
            throw new ForbiddenException("Only DONOR or approved PATIENT accounts can create listings");
        }

        MedicineCatalog catalog = catalogRepository.findById(request.getCatalogId())
                .orElseThrow(() -> new ResourceNotFoundException("Medicine catalog entry not found: " + request.getCatalogId()));

        if (!catalog.isActive()) {
            throw new BadRequestException("Medicine catalog entry is inactive: " + catalog.getCode());
        }

        // NMRA status check
        if ("NOT_REGISTERED".equalsIgnoreCase(catalog.getNmraStatus())) {
            throw new BadRequestException("Medicines not registered with NMRA cannot be listed on CAPSULE");
        }

        // Handling class checks
        String handlingClass = catalog.getHandlingClass();
        if ("C".equalsIgnoreCase(handlingClass)) {
            throw new BadRequestException("Handling class C medicines are clinician-administered and cannot be listed on CAPSULE");
        }
        if ("B".equalsIgnoreCase(handlingClass) && !isPharmacy) {
            throw new BadRequestException("Handling class B (refrigerated/self-injected) medicines can only be donated by verified PHARMACY donors");
        }

        // Expiry / shelf-life check (minimum 6 months from today)
        validateShelfLife(request.getExpiryDate());

        // Dosage form check
        validateAllowedDosageForm(catalog.getId(), request.getDosageForm(), catalog.getCode());

        // Quantity unit compatibility check
        quantityUnitValidator.validate(request.getDosageForm(), request.getQuantityUnit());

        // Strength normalization & mutual exclusivity
        BigDecimal normValue = null;
        String normUnit = null;
        String normLabel = null;

        strengthNormalizer.validateMutualExclusivity(
                catalog.isCombination(),
                request.getStrengthValue(),
                request.getStrengthUnit(),
                request.getStrengthLabel());

        if (catalog.isCombination()) {
            normLabel = strengthNormalizer.validateCombinationLabel(request.getStrengthLabel());
        } else {
            StrengthNormalizer.NormalizedStrength norm = strengthNormalizer.normalize(
                    request.getStrengthValue(), request.getStrengthUnit());
            normValue = norm.value();
            normUnit = norm.unit().name();
        }

        // Validate photos
        if (request.getPhotoFileIds() == null || request.getPhotoFileIds().isEmpty()) {
            throw new BadRequestException("At least 1 photo is required");
        }
        if (request.getPhotoFileIds().size() > 5) {
            throw new BadRequestException("Listing cannot have more than 5 photos");
        }
        Set<UUID> uniquePhotoIds = new HashSet<>(request.getPhotoFileIds());
        if (uniquePhotoIds.size() != request.getPhotoFileIds().size()) {
            throw new BadRequestException("Duplicate photo file IDs in listing request");
        }

        List<StoredFile> validFiles = new ArrayList<>();
        for (UUID fileId : request.getPhotoFileIds()) {
            StoredFile file = storedFileRepository.findById(fileId)
                    .orElseThrow(() -> new BadRequestException("Referenced photo file not found: " + fileId));
            if (!file.getOwnerId().equals(currentUserId)) {
                throw new BadRequestException("Photo file " + fileId + " does not belong to the submitting user");
            }
            if (file.getPurpose() != FilePurpose.MEDICINE_PHOTO) {
                throw new BadRequestException("Photo file " + fileId + " purpose must be MEDICINE_PHOTO");
            }
            if (listingPhotoRepository.existsByFileId(fileId)) {
                throw new BadRequestException("Photo file " + fileId + " is already attached to another listing");
            }
            validFiles.add(file);
        }

        Listing listing = Listing.builder()
                .donor(donor)
                .catalog(catalog)
                .strengthValue(normValue)
                .strengthUnit(normUnit)
                .strengthLabel(normLabel)
                .dosageForm(request.getDosageForm())
                .quantityTotal(request.getQuantityTotal())
                .quantityReserved(0)
                .quantityHandedOver(0)
                .quantityUnit(request.getQuantityUnit())
                .batchNumber(request.getBatchNumber())
                .expiryDate(request.getExpiryDate())
                .listingType(request.getListingType())
                .priceNote(request.getPriceNote())
                .packagingSealed(request.getPackagingSealed() == null || request.getPackagingSealed())
                .storageNote(request.getStorageNote())
                .status(ListingStatus.PENDING)
                .specialRiskVerified(false)
                .build();

        Listing savedListing = listingRepository.save(listing);

        for (StoredFile photoFile : validFiles) {
            ListingPhoto photo = ListingPhoto.builder()
                    .listing(savedListing)
                    .file(photoFile)
                    .build();
            listingPhotoRepository.save(photo);
            savedListing.getPhotos().add(photo);
        }

        log.info("Listing created: id={} by donor={} for catalog={}", savedListing.getId(), currentUserId, catalog.getCode());

        // Trigger advisory OCR check on first label photo (never blocks listing creation)
        try {
            ocrVerificationService.verifyListing(savedListing, request.getPhotoFileIds());
        } catch (Exception e) {
            log.warn("OCR hook skipped for listing {}: {}", savedListing.getId(), e.getClass().getSimpleName());
        }

        return mapToResponse(savedListing);
    }

    @Transactional(readOnly = true)
    public PageResponse<ListingResponse> getDonorListings(UUID donorId, ListingStatus status, Pageable pageable) {
        Page<Listing> page;
        if (status != null) {
            page = listingRepository.findByDonorIdAndStatus(donorId, status, pageable);
        } else {
            page = listingRepository.findByDonorId(donorId, pageable);
        }
        return PageResponse.of(page.map(this::mapToResponse));
    }

    @Transactional(readOnly = true)
    public ListingResponse getDonorListingById(UUID listingId, UUID donorId) {
        Listing listing = listingRepository.findByIdAndDonorId(listingId, donorId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found or access denied: " + listingId));
        return mapToResponse(listing);
    }

    @Transactional
    public ListingResponse updateListing(UUID listingId, UpdateListingRequest request, UUID donorId) {
        Listing listing = listingRepository.findByIdAndDonorId(listingId, donorId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found or access denied: " + listingId));

        if (listing.getStatus() != ListingStatus.PENDING &&
            listing.getStatus() != ListingStatus.APPROVED &&
            listing.getStatus() != ListingStatus.REJECTED) {
            throw new BadRequestException("Listing cannot be updated in status: " + listing.getStatus());
        }

        // Editing while quantity_reserved > 0 is rejected
        if (listing.getQuantityReserved() > 0) {
            throw new ConflictException("Cannot edit listing while " + listing.getQuantityReserved() +
                    " units are reserved for pending claims");
        }

        boolean wasApproved = listing.getStatus() == ListingStatus.APPROVED;
        boolean wasRejected = listing.getStatus() == ListingStatus.REJECTED;
        boolean criticalFieldChanged = false;

        // 1. Expiry date
        if (request.getExpiryDate() != null && !request.getExpiryDate().equals(listing.getExpiryDate())) {
            validateShelfLife(request.getExpiryDate());
            listing.setExpiryDate(request.getExpiryDate());
            criticalFieldChanged = true;
        }

        // 2. Batch number
        if (request.getBatchNumber() != null && !request.getBatchNumber().equals(listing.getBatchNumber())) {
            listing.setBatchNumber(request.getBatchNumber());
            criticalFieldChanged = true;
        }

        // 3. Dosage form
        if (request.getDosageForm() != null && request.getDosageForm() != listing.getDosageForm()) {
            validateAllowedDosageForm(listing.getCatalog().getId(), request.getDosageForm(), listing.getCatalog().getCode());
            quantityUnitValidator.validate(request.getDosageForm(), listing.getQuantityUnit());
            listing.setDosageForm(request.getDosageForm());
            criticalFieldChanged = true;
        }

        // 4. Strength
        if (request.getStrengthValue() != null || request.getStrengthUnit() != null || request.getStrengthLabel() != null) {
            BigDecimal newVal = request.getStrengthValue() != null ? request.getStrengthValue() : listing.getStrengthValue();
            String newUnit = request.getStrengthUnit() != null ? request.getStrengthUnit() : listing.getStrengthUnit();
            String newLabel = request.getStrengthLabel() != null ? request.getStrengthLabel() : listing.getStrengthLabel();

            strengthNormalizer.validateMutualExclusivity(
                    listing.getCatalog().isCombination(),
                    newVal,
                    newUnit,
                    newLabel);

            BigDecimal normVal = null;
            String normUnit = null;
            String normLabel = null;

            if (listing.getCatalog().isCombination()) {
                normLabel = strengthNormalizer.validateCombinationLabel(newLabel);
            } else {
                StrengthNormalizer.NormalizedStrength norm = strengthNormalizer.normalize(newVal, newUnit);
                normVal = norm.value();
                normUnit = norm.unit().name();
            }

            if (!Objects.equals(normVal, listing.getStrengthValue()) ||
                !Objects.equals(normUnit, listing.getStrengthUnit()) ||
                !Objects.equals(normLabel, listing.getStrengthLabel())) {
                listing.setStrengthValue(normVal);
                listing.setStrengthUnit(normUnit);
                listing.setStrengthLabel(normLabel);
                criticalFieldChanged = true;
            }
        }

        // 5. Quantity total
        if (request.getQuantityTotal() != null && !request.getQuantityTotal().equals(listing.getQuantityTotal())) {
            if (request.getQuantityTotal() <= 0) {
                throw new BadRequestException("Quantity total must be positive");
            }
            if (request.getQuantityTotal() < (listing.getQuantityReserved() + listing.getQuantityHandedOver())) {
                throw new BadRequestException("Quantity total cannot be less than already reserved and handed over units");
            }
            listing.setQuantityTotal(request.getQuantityTotal());
            criticalFieldChanged = true;
        }

        // 6. Notes & Packaging
        if (request.getPriceNote() != null) {
            listing.setPriceNote(request.getPriceNote());
        }
        if (request.getPackagingSealed() != null) {
            listing.setPackagingSealed(request.getPackagingSealed());
        }
        if (request.getStorageNote() != null) {
            listing.setStorageNote(request.getStorageNote());
        }

        // Once a listing is APPROVED, changes to expiry_date, batch_number, strength, dosage_form or quantity_total send it back to PENDING (clearing verified_by/at and special-risk fields)
        if (wasRejected) {
            // Every creation validation runs again
            validateShelfLife(listing.getExpiryDate());
            validateAllowedDosageForm(listing.getCatalog().getId(), listing.getDosageForm(), listing.getCatalog().getCode());
            quantityUnitValidator.validate(listing.getDosageForm(), listing.getQuantityUnit());
            if ("NOT_REGISTERED".equalsIgnoreCase(listing.getCatalog().getNmraStatus())) {
                throw new BadRequestException("Medicines not registered with NMRA cannot be listed on CAPSULE");
            }
            if ("C".equalsIgnoreCase(listing.getCatalog().getHandlingClass())) {
                throw new BadRequestException("Handling class C medicines cannot be listed");
            }
            if ("B".equalsIgnoreCase(listing.getCatalog().getHandlingClass()) && listing.getDonor().getDonorType() != DonorType.PHARMACY) {
                throw new BadRequestException("Handling class B medicines can only be donated by verified PHARMACY donors");
            }
            strengthNormalizer.validateMutualExclusivity(
                    listing.getCatalog().isCombination(),
                    listing.getStrengthValue(),
                    listing.getStrengthUnit(),
                    listing.getStrengthLabel());

            listing.setStatus(ListingStatus.PENDING);
            listing.setRejectionReason(null);
            listing.setVerifiedBy(null);
            listing.setVerifiedAt(null);
            listing.setSpecialRiskVerified(false);
            listing.setSpecialRiskVerifiedBy(null);
            listing.setSpecialRiskVerifiedAt(null);
            log.info("REJECTED listing {} returned to PENDING after donor edits", listingId);
        } else if (wasApproved && criticalFieldChanged) {
            listing.setStatus(ListingStatus.PENDING);
            listing.setVerifiedBy(null);
            listing.setVerifiedAt(null);
            listing.setSpecialRiskVerified(false);
            listing.setSpecialRiskVerifiedBy(null);
            listing.setSpecialRiskVerifiedAt(null);
            log.info("Listing {} reverted to PENDING due to critical field changes", listingId);
        }

        return mapToResponse(listingRepository.save(listing));
    }

    @Transactional
    public ListingResponse withdrawListing(UUID listingId, UUID donorId) {
        Listing listing = listingRepository.findByIdWithPessimisticLock(listingId)
                .filter(l -> l.getDonor().getId().equals(donorId))
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found or access denied: " + listingId));

        if (listing.getStatus() == ListingStatus.WITHDRAWN || listing.getStatus() == ListingStatus.COMPLETED) {
            throw new BadRequestException("Listing is already in terminal status: " + listing.getStatus());
        }

        // Assumption 24: A donor cannot withdraw a listing while quantity_reserved > 0
        if (listing.getQuantityReserved() > 0) {
            throw new ConflictException("Cannot withdraw listing while " + listing.getQuantityReserved() +
                    " units are reserved for pending claims");
        }

        // Cancel any unapproved REQUESTED claims on this listing and notify affected patients
        List<Claim> requestedClaims = claimRepository.findRequestedClaimsByListingId(listing.getId());
        for (Claim claim : requestedClaims) {
            claim.setStatus(ClaimStatus.CANCELLED);
            claim.setCancelReason("Listing was withdrawn by donor");
            claim.setCancelledBy(donorId);
            claim.setCancelledAt(Instant.now());
            claimRepository.save(claim);

            notificationService.create(
                    claim.getPatient().getId(),
                    "CLAIM_CANCELLED",
                    "Claim Request Cancelled",
                    "The listing for " + listing.getCatalog().getDisplayName() + " was withdrawn by the donor.",
                    claim.getId()
            );
        }

        listing.setStatus(ListingStatus.WITHDRAWN);
        return mapToResponse(listingRepository.save(listing));
    }

    public ListingResponse mapToResponse(Listing listing) {
        MedicineCatalog cat = listing.getCatalog();
        List<UUID> photoIds = listingPhotoRepository.findByListingId(listing.getId()).stream()
                .map(lp -> lp.getFile().getId())
                .toList();

        boolean nmraWarning = "UNKNOWN".equalsIgnoreCase(cat.getNmraStatus());

        return ListingResponse.builder()
                .id(listing.getId())
                .donorId(listing.getDonor().getId())
                .donorType(listing.getDonor().getDonorType())
                .catalogId(cat.getId())
                .catalogCode(cat.getCode())
                .medicineName(cat.getDisplayName())
                .handlingClass(cat.getHandlingClass())
                .nmraStatus(cat.getNmraStatus())
                .nmraWarning(nmraWarning)
                .strengthValue(listing.getStrengthValue())
                .strengthUnit(listing.getStrengthUnit())
                .strengthLabel(listing.getStrengthLabel())
                .dosageForm(listing.getDosageForm())
                .quantityTotal(listing.getQuantityTotal())
                .quantityReserved(listing.getQuantityReserved())
                .quantityHandedOver(listing.getQuantityHandedOver())
                .quantityAvailable(listing.getQuantityAvailable())
                .quantityUnit(listing.getQuantityUnit())
                .batchNumber(listing.getBatchNumber())
                .expiryDate(listing.getExpiryDate())
                .listingType(listing.getListingType())
                .priceNote(listing.getPriceNote())
                .packagingSealed(listing.isPackagingSealed())
                .storageNote(listing.getStorageNote())
                .status(listing.getStatus())
                .rejectionReason(listing.getRejectionReason())
                .specialRiskVerified(listing.isSpecialRiskVerified())
                .specialRiskVerifiedBy(listing.getSpecialRiskVerifiedBy() != null ? listing.getSpecialRiskVerifiedBy().getId() : null)
                .specialRiskVerifiedAt(listing.getSpecialRiskVerifiedAt())
                .verifiedBy(listing.getVerifiedBy() != null ? listing.getVerifiedBy().getId() : null)
                .verifiedAt(listing.getVerifiedAt())
                .version(listing.getVersion())
                .photoFileIds(photoIds)
                .ocrResult(ocrVerificationService.getLatestResult(OcrSubjectType.LISTING, listing.getId()))
                .createdAt(listing.getCreatedAt())
                .updatedAt(listing.getUpdatedAt())
                .build();
    }

    private void validateShelfLife(LocalDate expiryDate) {
        LocalDate minExpiryAllowed = LocalDate.now().plusMonths(minShelfLifeMonths);
        if (expiryDate.isBefore(minExpiryAllowed)) {
            throw new BadRequestException("Listing expiry date must have at least " + minShelfLifeMonths +
                    " months of remaining shelf life (earliest allowed: " + minExpiryAllowed + ")");
        }
    }

    private void validateAllowedDosageForm(UUID catalogId, DosageForm dosageForm, String catalogCode) {
        if (!dosageFormRepository.existsByCatalogIdAndDosageForm(catalogId, dosageForm)) {
            throw new BadRequestException(dosageForm +
                    " is not an allowed dosage form for catalog entry: " + catalogCode);
        }
    }
}
