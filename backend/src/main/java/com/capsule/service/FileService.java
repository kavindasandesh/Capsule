package com.capsule.service;

import com.capsule.domain.*;
import com.capsule.dto.FileUploadResponse;
import com.capsule.exception.BadRequestException;
import com.capsule.exception.PayloadTooLargeException;
import com.capsule.exception.RateLimitExceededException;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.ClaimRepository;
import com.capsule.repository.DoctorConfirmationRepository;
import com.capsule.repository.ListingPhotoRepository;
import com.capsule.repository.PrescriptionFileRepository;
import com.capsule.repository.StoredFileRepository;
import com.capsule.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileService {

    private static final byte[] JPEG_MAGIC = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_MAGIC  = {(byte) 0x89, 0x50, 0x4E, 0x47};
    private static final byte[] PDF_MAGIC  = {0x25, 0x50, 0x44, 0x46}; // %PDF

    private static final Set<FilePurpose> PATIENT_PURPOSES  = Set.of(FilePurpose.NIC, FilePurpose.PRESCRIPTION);
    private static final Set<FilePurpose> DONOR_PURPOSES    = Set.of(FilePurpose.NIC, FilePurpose.PHARMACY_LICENSE, FilePurpose.MEDICINE_PHOTO);
    private static final Set<FilePurpose> DOCTOR_PURPOSES   = Set.of(FilePurpose.NIC);
    private static final Set<FilePurpose> APPROVED_PATIENT_EXTRA = Set.of(FilePurpose.MEDICINE_PHOTO);

    @Value("${capsule.storage.max-file-size-bytes:10485760}")
    private long maxFileSizeBytes;

    @Value("${capsule.storage.max-uploads-per-hour:30}")
    private int maxUploadsPerHour;

    @Value("${capsule.storage.user-quota-mb:100}")
    private long userQuotaMb;

    private final StoredFileRepository storedFileRepository;
    private final FileStorageService fileStorageService;
    private final AuditService auditService;
    private final PrescriptionFileRepository prescriptionFileRepository;
    private final DoctorConfirmationRepository doctorConfirmationRepository;
    private final ClaimRepository claimRepository;
    private final ListingPhotoRepository listingPhotoRepository;

    @Transactional
    public FileUploadResponse upload(MultipartFile file, FilePurpose purpose, User uploader) {
        validatePurposeForRole(purpose, uploader);
        validateUploadLimits(uploader.getId(), file.getSize());
        validateFileSize(file);
        String detectedContentType = validateMagicBytes(file);
        String safeOriginalName = sanitizeFilename(file.getOriginalFilename());

        // Create a placeholder UUID so we can use it as GCM AAD
        UUID fileId = UUID.randomUUID();

        FileStorageService.StorageResult result;
        try (InputStream is = file.getInputStream()) {
            result = fileStorageService.store(fileId, is, file.getSize());
        } catch (IOException e) {
            throw new BadRequestException("Cannot read uploaded file: " + e.getMessage());
        }

        StoredFile storedFile = StoredFile.builder()
                .id(fileId)
                .ownerId(uploader.getId())
                .purpose(purpose)
                .originalName(safeOriginalName)
                .contentType(detectedContentType)
                .sizeBytes(file.getSize())
                .storageKey(result.storageKey())
                .encryptionIv(result.iv())
                .build();

        StoredFile saved = storedFileRepository.save(storedFile);
        log.info("File uploaded: id={} purpose={} owner={}", saved.getId(), purpose, uploader.getId());

        return mapToFileUploadResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<FileUploadResponse> getMyFiles(UUID ownerId, FilePurpose purpose) {
        List<StoredFile> files = (purpose != null)
                ? storedFileRepository.findByOwnerIdAndPurpose(ownerId, purpose)
                : storedFileRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId);
        return files.stream()
                .map(this::mapToFileUploadResponse)
                .toList();
    }

    @Transactional
    public FileDownloadData download(UUID fileId, User requester) {
        StoredFile stored = storedFileRepository.findById(fileId)
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));

        boolean isOwner = stored.getOwnerId().equals(requester.getId());
        boolean isAdmin = requester.getRole() == UserRole.ADMIN;

        // An assigned DOCTOR with a PENDING confirmation (for the PRESCRIPTION or a CLAIM referencing it)
        // can download that prescription's files (purpose PRESCRIPTION only, never NIC)
        boolean isAssignedDoctor = false;
        if (requester.getRole() == UserRole.DOCTOR && stored.getPurpose() == FilePurpose.PRESCRIPTION) {
            Optional<PrescriptionFile> pFile = prescriptionFileRepository.findByFileId(fileId);
            if (pFile.isPresent()) {
                UUID prescriptionId = pFile.get().getPrescription().getId();
                isAssignedDoctor = doctorConfirmationRepository.existsByTargetTypeAndTargetIdAndDoctorIdAndStatus(
                        DoctorConfirmationTargetType.PRESCRIPTION,
                        prescriptionId,
                        requester.getId(),
                        DoctorConfirmationStatus.PENDING
                );
                if (!isAssignedDoctor) {
                    isAssignedDoctor = claimRepository.findByPrescriptionId(prescriptionId).stream()
                            .anyMatch(c -> doctorConfirmationRepository.existsByTargetTypeAndTargetIdAndDoctorIdAndStatus(
                                    DoctorConfirmationTargetType.CLAIM,
                                    c.getId(),
                                    requester.getId(),
                                    DoctorConfirmationStatus.PENDING
                            ));
                }
            }
        }

        // An approved active user can view MEDICINE_PHOTO files attached to an APPROVED/RESERVED listing from an approved donor
        boolean isApprovedListingPhoto = false;
        if (stored.getPurpose() == FilePurpose.MEDICINE_PHOTO
                && !requester.isBlocked()
                && requester.getVerificationStatus() == VerificationStatus.APPROVED) {
            Optional<ListingPhoto> lPhoto = listingPhotoRepository.findByFileId(fileId);
            if (lPhoto.isPresent()) {
                Listing listing = lPhoto.get().getListing();
                isApprovedListingPhoto = (listing.getStatus() == ListingStatus.APPROVED || listing.getStatus() == ListingStatus.RESERVED)
                        && !listing.getDonor().isBlocked()
                        && listing.getDonor().getVerificationStatus() == VerificationStatus.APPROVED;
            }
        }

        if (!isOwner && !isAdmin && !isAssignedDoctor && !isApprovedListingPhoto) {
            throw new ResourceNotFoundException("File not found");
        }

        byte[] plaintext = fileStorageService.load(stored.getStorageKey(), stored.getId(), stored.getEncryptionIv());

        // Write PII-free audit log for admin downloads
        if (isAdmin && !isOwner) {
            auditService.record(
                    requester.getId(),
                    "FILE_DOWNLOAD",
                    "stored_files",
                    fileId,
                    "{\"action\":\"FILE_DOWNLOAD\",\"purpose\":\"" + stored.getPurpose().name() + "\"}"
            );
        }

        return new FileDownloadData(plaintext, stored.getContentType(), stored.getOriginalName());
    }

    public FileUploadResponse mapToFileUploadResponse(StoredFile stored) {
        return FileUploadResponse.builder()
                .id(stored.getId())
                .purpose(stored.getPurpose())
                .originalName(stored.getOriginalName())
                .contentType(stored.getContentType())
                .sizeBytes(stored.getSizeBytes())
                .createdAt(stored.getCreatedAt())
                .build();
    }

    // ── Validation helpers ────────────────────────────────────────────────────

    private void validatePurposeForRole(FilePurpose purpose, User user) {
        boolean allowed = switch (user.getRole()) {
            case PATIENT -> {
                if (user.getVerificationStatus() == VerificationStatus.APPROVED) {
                    yield PATIENT_PURPOSES.contains(purpose) || APPROVED_PATIENT_EXTRA.contains(purpose);
                }
                yield PATIENT_PURPOSES.contains(purpose);
            }
            case DONOR   -> DONOR_PURPOSES.contains(purpose);
            case DOCTOR  -> DOCTOR_PURPOSES.contains(purpose);
            case ADMIN   -> true; // admin can upload any purpose
        };
        if (!allowed) {
            throw new BadRequestException("Purpose " + purpose + " is not allowed for role " + user.getRole());
        }
    }

    private void validateUploadLimits(UUID ownerId, long incomingFileSize) {
        java.time.Instant oneHourAgo = java.time.Instant.now().minus(1, java.time.temporal.ChronoUnit.HOURS);
        long uploadsInLastHour = storedFileRepository.countByOwnerIdAndCreatedAtGreaterThanEqual(ownerId, oneHourAgo);
        if (uploadsInLastHour >= maxUploadsPerHour) {
            throw new RateLimitExceededException("Upload hourly limit of " + maxUploadsPerHour + " files exceeded");
        }

        long currentUsageBytes = storedFileRepository.sumSizeBytesByOwnerId(ownerId);
        long quotaBytes = userQuotaMb * 1024L * 1024L;
        if (currentUsageBytes + incomingFileSize > quotaBytes) {
            throw new PayloadTooLargeException("User storage quota of " + userQuotaMb + " MB exceeded");
        }
    }

    private void validateFileSize(MultipartFile file) {
        if (file.isEmpty()) {
            throw new BadRequestException("Uploaded file is empty");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new BadRequestException(
                    "File exceeds the maximum allowed size of " + (maxFileSizeBytes / (1024 * 1024)) + " MB");
        }
    }

    /**
     * Validate file content by inspecting magic bytes, not the MIME type header.
     * @return the detected canonical MIME type.
     */
    private String validateMagicBytes(MultipartFile file) {
        byte[] header;
        try (InputStream is = file.getInputStream()) {
            header = is.readNBytes(8);
        } catch (IOException e) {
            throw new BadRequestException("Cannot read file for validation");
        }

        if (startsWith(header, JPEG_MAGIC)) {
            return "image/jpeg";
        }
        if (startsWith(header, PNG_MAGIC)) {
            return "image/png";
        }
        if (startsWith(header, PDF_MAGIC)) {
            return "application/pdf";
        }
        throw new BadRequestException("Only JPEG, PNG, and PDF files are accepted. The uploaded file is not a valid format.");
    }

    private boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) return false;
        }
        return true;
    }

    /**
     * Sanitize filename: extract filename part only (strip paths/traversal),
     * and replace dangerous characters.
     */
    public static String sanitizeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "upload";
        }
        // Extract base filename if it has path separators
        String name = originalFilename;
        int lastSlash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (lastSlash >= 0) {
            name = name.substring(lastSlash + 1);
        }
        // Strip out any remaining relative path prefixes
        name = name.replaceAll("^\\.+", "").trim();
        // Remove any control characters or characters that could be dangerous
        name = name.replaceAll("[^a-zA-Z0-9._\\-() ]", "_");
        // Truncate to 255 chars
        if (name.length() > 255) {
            name = name.substring(0, 255);
        }
        return name.isBlank() ? "upload" : name;
    }

    public record FileDownloadData(byte[] data, String contentType, String originalName) {}
}
