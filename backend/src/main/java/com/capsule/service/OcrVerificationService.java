package com.capsule.service;

import com.capsule.domain.*;
import com.capsule.dto.OcrResultResponse;
import com.capsule.repository.OcrResultRepository;
import com.capsule.repository.StoredFileRepository;
import com.capsule.storage.FileStorageService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * Coordinates advisory OCR verification for prescriptions and medicine listings.
 * Never throws on OCR failure, never blocks submissions, and never persists raw OCR text or PII logs.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OcrVerificationService {

    private static final long MAX_OCR_IMAGE_BYTES = 5L * 1024L * 1024L;
    private static final Set<String> OCR_IMAGE_TYPES = Set.of("image/jpeg", "image/png");

    private final OcrClient ocrClient;
    private final OcrResultRepository ocrResultRepository;
    private final StoredFileRepository storedFileRepository;
    private final FileStorageService fileStorageService;
    private final ObjectMapper objectMapper;

    @Value("${capsule.ocr.enabled:true}")
    private boolean ocrEnabled;

    @Transactional
    public void verifyPrescription(
            Prescription prescription,
            List<UUID> fileIds,
            String genericName,
            String strength,
            String dosageForm,
            Integer quantity) {
        if (!ocrEnabled || prescription == null || prescription.getId() == null || fileIds == null || fileIds.isEmpty()) {
            return;
        }
        StoredFile firstFile = storedFileRepository.findById(fileIds.get(0)).orElse(null);
        if (firstFile == null) {
            return;
        }

        OcrResultResponse result;
        if (!OCR_IMAGE_TYPES.contains(firstFile.getContentType())) {
            result = OcrClient.unavailable(
                    "Uploaded prescription is " + firstFile.getContentType() +
                            " (OCR supports JPEG/PNG only); route to manual review.");
        } else if (firstFile.getSizeBytes() > MAX_OCR_IMAGE_BYTES) {
            result = OcrClient.unavailable(
                    "Prescription image exceeds OCR 5 MB limit; route to manual review.");
        } else {
            try {
                byte[] bytes = fileStorageService.load(
                        firstFile.getStorageKey(), firstFile.getId(), firstFile.getEncryptionIv());
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("generic_name", genericName);
                details.put("strength", strength);
                details.put("dosage_form", dosageForm);
                if (quantity != null && quantity > 0) {
                    details.put("quantity", quantity);
                }
                if (prescription.getIssuedDate() != null) {
                    details.put("prescription_date", prescription.getIssuedDate().toString());
                }
                result = ocrClient.checkPrescription(bytes, firstFile.getOriginalName(), details);
            } catch (Exception e) {
                log.warn("OCR prescription verification skipped for id={} errorType={}",
                        prescription.getId(), e.getClass().getSimpleName());
                result = OcrClient.unavailable("OCR not available; route submission to manual review.");
            }
        }

        persistResult(OcrSubjectType.PRESCRIPTION, prescription.getId(), result);
    }

    @Transactional
    public void verifyListing(Listing listing, List<UUID> photoFileIds) {
        if (!ocrEnabled || listing == null || listing.getId() == null || photoFileIds == null || photoFileIds.isEmpty()) {
            return;
        }
        StoredFile firstFile = storedFileRepository.findById(photoFileIds.get(0)).orElse(null);
        if (firstFile == null) {
            return;
        }

        OcrResultResponse result;
        if (!OCR_IMAGE_TYPES.contains(firstFile.getContentType())) {
            result = OcrClient.unavailable(
                    "Uploaded label is " + firstFile.getContentType() +
                            " (OCR supports JPEG/PNG only); route to manual review.");
        } else if (firstFile.getSizeBytes() > MAX_OCR_IMAGE_BYTES) {
            result = OcrClient.unavailable(
                    "Medicine label image exceeds OCR 5 MB limit; route to manual review.");
        } else {
            try {
                byte[] bytes = fileStorageService.load(
                        firstFile.getStorageKey(), firstFile.getId(), firstFile.getEncryptionIv());
                String strength = (listing.getStrengthLabel() != null && !listing.getStrengthLabel().isBlank())
                        ? listing.getStrengthLabel()
                        : (listing.getStrengthValue() != null
                                ? listing.getStrengthValue().stripTrailingZeros().toPlainString() + " " +
                                    (listing.getStrengthUnit() != null ? listing.getStrengthUnit().toLowerCase() : "")
                                : "");
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("medicine_name", listing.getCatalog().getDisplayName());
                if (listing.getCatalog().getExampleBrand() != null && !listing.getCatalog().getExampleBrand().isBlank()) {
                    details.put("brand", listing.getCatalog().getExampleBrand());
                }
                details.put("strength", strength.trim());
                details.put("dosage_form", listing.getDosageForm().name().replace('_', ' '));
                if (listing.getBatchNumber() != null && !listing.getBatchNumber().isBlank()) {
                    details.put("batch_number", listing.getBatchNumber());
                }
                if (listing.getExpiryDate() != null) {
                    details.put("expiry_date", listing.getExpiryDate().toString());
                }
                result = ocrClient.checkLabel(bytes, firstFile.getOriginalName(), details);
            } catch (Exception e) {
                log.warn("OCR listing verification skipped for id={} errorType={}",
                        listing.getId(), e.getClass().getSimpleName());
                result = OcrClient.unavailable("OCR not available; route submission to manual review.");
            }
        }

        persistResult(OcrSubjectType.LISTING, listing.getId(), result);
    }

    @Transactional(readOnly = true)
    public OcrResultResponse getLatestResult(OcrSubjectType subjectType, UUID subjectId) {
        if (subjectId == null) {
            return null;
        }
        return ocrResultRepository
                .findTopBySubjectTypeAndSubjectIdOrderByCreatedAtDesc(subjectType, subjectId)
                .map(this::mapToResponse)
                .orElse(null);
    }

    private void persistResult(OcrSubjectType subjectType, UUID subjectId, OcrResultResponse dto) {
        try {
            OcrResult entity = OcrResult.builder()
                    .subjectType(subjectType)
                    .subjectId(subjectId)
                    .verdict(dto.getVerdict() != null ? dto.getVerdict() : OcrVerdict.WARN)
                    .ocrAvailable(dto.isOcrAvailable())
                    .confidence(dto.getConfidence())
                    .advisoryNotice(dto.getAdvisoryNotice() != null ? dto.getAdvisoryNotice() : OcrClient.DEFAULT_ADVISORY_NOTICE)
                    .fieldsJson(objectMapper.writeValueAsString(dto.getFields() != null ? dto.getFields() : List.of()))
                    .reasonsJson(objectMapper.writeValueAsString(dto.getReasons() != null ? dto.getReasons() : List.of()))
                    .warningsJson(objectMapper.writeValueAsString(dto.getWarnings() != null ? dto.getWarnings() : List.of()))
                    .processingTimeMs(dto.getProcessingTimeMs())
                    .createdAt(Instant.now())
                    .build();
            ocrResultRepository.save(entity);
            log.info("OCR result stored: subjectType={} subjectId={} verdict={} available={} timeMs={}",
                    subjectType, subjectId, entity.getVerdict(), entity.isOcrAvailable(), entity.getProcessingTimeMs());
        } catch (Exception e) {
            log.warn("Failed to persist OCR result for {} {}: errorType={}",
                    subjectType, subjectId, e.getClass().getSimpleName());
        }
    }

    private OcrResultResponse mapToResponse(OcrResult entity) {
        List<OcrResultResponse.OcrFieldResultDto> fields = List.of();
        List<String> reasons = List.of();
        List<String> warnings = List.of();
        try {
            fields = objectMapper.readValue(entity.getFieldsJson(), new TypeReference<>() {});
        } catch (Exception ignored) {
        }
        try {
            reasons = objectMapper.readValue(entity.getReasonsJson(), new TypeReference<>() {});
        } catch (Exception ignored) {
        }
        try {
            warnings = objectMapper.readValue(entity.getWarningsJson(), new TypeReference<>() {});
        } catch (Exception ignored) {
        }
        return OcrResultResponse.builder()
                .verdict(entity.getVerdict())
                .ocrAvailable(entity.isOcrAvailable())
                .confidence(entity.getConfidence())
                .advisoryNotice(entity.getAdvisoryNotice())
                .fields(fields)
                .reasons(reasons)
                .warnings(warnings)
                .processingTimeMs(entity.getProcessingTimeMs())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
