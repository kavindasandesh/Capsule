package com.capsule.service;

import com.capsule.domain.*;
import com.capsule.dto.*;
import com.capsule.exception.BadRequestException;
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
import java.time.LocalDate;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class PrescriptionService {

    @Value("${capsule.prescription.validity-days:180}")
    private int defaultValidityDays;

    private final PrescriptionRepository prescriptionRepository;
    private final StoredFileRepository storedFileRepository;
    private final MedicineCatalogRepository catalogRepository;
    private final MedicineCatalogDosageFormRepository dosageFormRepository;
    private final StrengthNormalizer strengthNormalizer;
    private final QuantityUnitCompatibilityValidator quantityValidator;
    private final OcrVerificationService ocrVerificationService;

    @Transactional
    public PrescriptionResponse createPrescription(CreatePrescriptionRequest request, User patient) {
        if (patient.getRole() != UserRole.PATIENT) {
            throw new BadRequestException("Only users with role PATIENT can submit prescriptions");
        }
        if (patient.isBlocked()) {
            throw new ForbiddenException("Account has been blocked by an administrator");
        }
        if (patient.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new ForbiddenException("Account must be verified by an administrator before submitting prescriptions");
        }

        LocalDate today = LocalDate.now();
        if (request.getIssuedDate().isAfter(today)) {
            throw new BadRequestException("issued_date cannot be in the future");
        }

        LocalDate validUntil = request.getValidUntil() != null
                ? request.getValidUntil()
                : request.getIssuedDate().plusDays(defaultValidityDays);

        if (validUntil.isBefore(request.getIssuedDate())) {
            throw new BadRequestException("valid_until cannot be earlier than issued_date");
        }

        if (validUntil.isBefore(today)) {
            throw new BadRequestException("Prescription has already expired based on validity window (valid_until: " + validUntil + ")");
        }

        // Validate attached files
        validatePrescriptionFiles(request.getFileIds(), patient.getId());

        Prescription prescription = Prescription.builder()
                .patientId(patient.getId())
                .status("PENDING")
                .issuedDate(request.getIssuedDate())
                .validUntil(validUntil)
                .urgent(request.isUrgent())
                .build();

        // Process files
        for (UUID fileId : request.getFileIds()) {
            PrescriptionFile pf = PrescriptionFile.builder()
                    .prescription(prescription)
                    .fileId(fileId)
                    .build();
            prescription.getFiles().add(pf);
        }

        // Process line items
        for (PrescriptionItemRequest itemReq : request.getItems()) {
            PrescriptionItem item = processItem(itemReq, prescription);
            prescription.getItems().add(item);
        }

        Prescription saved = prescriptionRepository.save(prescription);
        log.info("Prescription created: id={} patient={} items={}", saved.getId(), patient.getId(), saved.getItems().size());

        // Trigger advisory OCR check on first prescription image (never blocks submission)
        if (!saved.getItems().isEmpty()) {
            PrescriptionItem firstItem = saved.getItems().get(0);
            String genericName = catalogRepository.findById(firstItem.getCatalogId())
                    .map(MedicineCatalog::getDisplayName)
                    .orElse("");
            String strength = (firstItem.getStrengthLabel() != null && !firstItem.getStrengthLabel().isBlank())
                    ? firstItem.getStrengthLabel()
                    : (firstItem.getStrengthValue() != null
                            ? firstItem.getStrengthValue().stripTrailingZeros().toPlainString() + " " +
                                (firstItem.getStrengthUnit() != null ? firstItem.getStrengthUnit().toLowerCase() : "")
                            : "");
            try {
                ocrVerificationService.verifyPrescription(
                        saved,
                        request.getFileIds(),
                        genericName,
                        strength.trim(),
                        firstItem.getDosageForm().name().replace('_', ' '),
                        firstItem.getQuantity());
            } catch (Exception e) {
                log.warn("OCR hook skipped for prescription {}: {}", saved.getId(), e.getClass().getSimpleName());
            }
        }

        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public Page<PrescriptionResponse> getMyPrescriptions(UUID patientId, Pageable pageable) {
        return prescriptionRepository.findByPatientIdOrderByCreatedAtDesc(patientId, pageable)
                .map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public PrescriptionResponse getMyPrescriptionById(UUID id, UUID patientId) {
        Prescription prescription = prescriptionRepository.findByIdAndPatientId(id, patientId)
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found"));
        return mapToResponse(prescription);
    }

    // ── Helper methods ────────────────────────────────────────────────────────

    private void validatePrescriptionFiles(List<UUID> fileIds, UUID patientId) {
        Set<UUID> uniqueIds = new HashSet<>(fileIds);
        if (uniqueIds.size() != fileIds.size()) {
            throw new BadRequestException("Duplicate file IDs in prescription request");
        }

        for (UUID fileId : uniqueIds) {
            StoredFile file = storedFileRepository.findById(fileId)
                    .orElseThrow(() -> new BadRequestException("Referenced file does not exist: " + fileId));

            if (!file.getOwnerId().equals(patientId)) {
                throw new BadRequestException("File does not belong to the submitting patient: " + fileId);
            }

            if (file.getPurpose() != FilePurpose.PRESCRIPTION) {
                throw new BadRequestException("File purpose must be PRESCRIPTION, got: " + file.getPurpose());
            }

            if (storedFileRepository.isAttachedToPrescription(fileId)) {
                throw new BadRequestException("File has already been attached to another prescription: " + fileId);
            }
        }
    }

    private PrescriptionItem processItem(PrescriptionItemRequest req, Prescription prescription) {
        MedicineCatalog catalog = catalogRepository.findById(req.getCatalogId())
                .orElseThrow(() -> new BadRequestException("Medicine catalog entry not found: " + req.getCatalogId()));

        if (!catalog.isActive()) {
            throw new BadRequestException("Medicine catalog entry is inactive: " + catalog.getDisplayName());
        }

        // Validate dosage form belongs to catalog allowed forms
        List<MedicineCatalogDosageForm> allowedForms = dosageFormRepository.findByCatalogId(catalog.getId());
        boolean formAllowed = allowedForms.stream()
                .anyMatch(df -> df.getDosageForm() == req.getDosageForm());
        if (!formAllowed) {
            throw new BadRequestException("Dosage form " + req.getDosageForm() +
                    " is not an allowed dosage form for catalog entry: " + catalog.getDisplayName());
        }

        // Validate quantity_unit compatibility with dosage_form
        quantityValidator.validate(req.getDosageForm(), req.getQuantityUnit());

        // Strength mutual exclusivity & normalization
        strengthNormalizer.validateMutualExclusivity(
                catalog.isCombination(),
                req.getStrengthValue(),
                req.getStrengthUnit(),
                req.getStrengthLabel());

        BigDecimal normValue = null;
        String normUnit = null;
        String normLabel = null;

        if (catalog.isCombination()) {
            normLabel = strengthNormalizer.validateCombinationLabel(req.getStrengthLabel());
        } else {
            StrengthNormalizer.NormalizedStrength ns = strengthNormalizer.normalize(
                    req.getStrengthValue(), req.getStrengthUnit());
            normValue = ns.value();
            normUnit = ns.unit().name();
        }

        return PrescriptionItem.builder()
                .prescription(prescription)
                .catalogId(catalog.getId())
                .strengthValue(normValue)
                .strengthUnit(normUnit)
                .strengthLabel(normLabel)
                .dosageForm(req.getDosageForm())
                .quantity(req.getQuantity())
                .quantityUnit(req.getQuantityUnit())
                .build();
    }

    public PrescriptionResponse mapToResponse(Prescription p) {
        List<UUID> fileIds = p.getFiles().stream().map(PrescriptionFile::getFileId).toList();

        List<PrescriptionItemResponse> itemResponses = p.getItems().stream().map(item -> {
            String genericName = catalogRepository.findById(item.getCatalogId())
                    .map(MedicineCatalog::getGenericName).orElse("");
            return PrescriptionItemResponse.builder()
                    .id(item.getId())
                    .catalogId(item.getCatalogId())
                    .genericName(genericName)
                    .strengthValue(item.getStrengthValue())
                    .strengthUnit(item.getStrengthUnit())
                    .strengthLabel(item.getStrengthLabel())
                    .dosageForm(item.getDosageForm())
                    .quantity(item.getQuantity())
                    .quantityUnit(item.getQuantityUnit())
                    .build();
        }).toList();

        return PrescriptionResponse.builder()
                .id(p.getId())
                .patientId(p.getPatientId())
                .status(p.getStatus())
                .rejectionReason(p.getRejectionReason())
                .issuedDate(p.getIssuedDate())
                .validUntil(p.getValidUntil())
                .urgent(p.isUrgent())
                .verifiedBy(p.getVerifiedBy())
                .verifiedAt(p.getVerifiedAt())
                .fileIds(fileIds)
                .items(itemResponses)
                .ocrResult(ocrVerificationService.getLatestResult(OcrSubjectType.PRESCRIPTION, p.getId()))
                .createdAt(p.getCreatedAt())
                .build();
    }
}
