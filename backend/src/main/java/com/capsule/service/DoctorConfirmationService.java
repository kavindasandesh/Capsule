package com.capsule.service;

import com.capsule.domain.Claim;
import com.capsule.domain.DoctorConfirmation;
import com.capsule.domain.DoctorConfirmationStatus;
import com.capsule.domain.DoctorConfirmationTargetType;
import com.capsule.domain.MedicineCatalog;
import com.capsule.domain.Prescription;
import com.capsule.domain.PrescriptionItem;
import com.capsule.domain.User;
import com.capsule.dto.DoctorConfirmationResponse;
import com.capsule.dto.PageResponse;
import com.capsule.dto.PrescriptionItemResponse;
import com.capsule.exception.BadRequestException;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.ClaimRepository;
import com.capsule.repository.DoctorConfirmationRepository;
import com.capsule.repository.MedicineCatalogRepository;
import com.capsule.repository.PrescriptionRepository;
import com.capsule.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DoctorConfirmationService {

    private final DoctorConfirmationRepository confirmationRepository;
    private final ClaimRepository claimRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final MedicineCatalogRepository catalogRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @Transactional(readOnly = true)
    public PageResponse<DoctorConfirmationResponse> getPendingConfirmations(UUID doctorId, Pageable pageable) {
        Page<DoctorConfirmation> page = confirmationRepository.findByDoctorIdAndStatus(
                doctorId, DoctorConfirmationStatus.PENDING, pageable);
        return PageResponse.of(page.map(this::mapToResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<DoctorConfirmationResponse> getConfirmations(UUID doctorId, DoctorConfirmationStatus status, Pageable pageable) {
        Page<DoctorConfirmation> page;
        if (status != null) {
            page = confirmationRepository.findByDoctorIdAndStatus(doctorId, status, pageable);
        } else {
            page = confirmationRepository.findByDoctorId(doctorId, pageable);
        }
        return PageResponse.of(page.map(this::mapToResponse));
    }

    @Transactional
    public DoctorConfirmationResponse confirm(UUID confirmationId, String note, UUID doctorId) {
        DoctorConfirmation confirmation = confirmationRepository.findByIdAndDoctorId(confirmationId, doctorId)
                .orElseThrow(() -> new ResourceNotFoundException("Confirmation not found or not assigned to doctor: " + confirmationId));

        if (confirmation.getStatus() != DoctorConfirmationStatus.PENDING) {
            throw new BadRequestException("Confirmation request has already been decided: " + confirmation.getStatus());
        }

        confirmation.setStatus(DoctorConfirmationStatus.CONFIRMED);
        confirmation.setDecidedAt(Instant.now());
        if (note != null && !note.isBlank()) {
            confirmation.setNote(note);
        }

        DoctorConfirmation saved = confirmationRepository.save(confirmation);

        // Notify admin
        notificationService.create(
                saved.getRequestedBy().getId(),
                "CONFIRMATION_DECIDED",
                "Doctor Confirmed Review",
                "Doctor " + saved.getDoctor().getFullName() + " confirmed review for " + saved.getTargetType(),
                saved.getId()
        );

        log.info("Doctor confirmation CONFIRMED: id={} by doctor={}", saved.getId(), doctorId);
        return mapToResponse(saved);
    }

    @Transactional
    public DoctorConfirmationResponse reject(UUID confirmationId, String note, UUID doctorId) {
        DoctorConfirmation confirmation = confirmationRepository.findByIdAndDoctorId(confirmationId, doctorId)
                .orElseThrow(() -> new ResourceNotFoundException("Confirmation not found or not assigned to doctor: " + confirmationId));

        if (confirmation.getStatus() != DoctorConfirmationStatus.PENDING) {
            throw new BadRequestException("Confirmation request has already been decided: " + confirmation.getStatus());
        }

        confirmation.setStatus(DoctorConfirmationStatus.REJECTED);
        confirmation.setDecidedAt(Instant.now());
        if (note != null && !note.isBlank()) {
            confirmation.setNote(note);
        }

        DoctorConfirmation saved = confirmationRepository.save(confirmation);

        // Notify admin
        notificationService.create(
                saved.getRequestedBy().getId(),
                "CONFIRMATION_DECIDED",
                "Doctor Rejected Review",
                "Doctor " + saved.getDoctor().getFullName() + " rejected review: " + note,
                saved.getId()
        );

        log.info("Doctor confirmation REJECTED: id={} by doctor={}", saved.getId(), doctorId);
        return mapToResponse(saved);
    }

    public DoctorConfirmationResponse mapToResponse(DoctorConfirmation dc) {
        DoctorConfirmationResponse.DoctorConfirmationResponseBuilder builder = DoctorConfirmationResponse.builder()
                .id(dc.getId())
                .targetType(dc.getTargetType())
                .targetId(dc.getTargetId())
                .requestedById(dc.getRequestedBy().getId())
                .doctorId(dc.getDoctor().getId())
                .doctorName(dc.getDoctor().getFullName())
                .doctorCouncilRegNo(dc.getDoctor().getDoctorCouncilRegNo())
                .status(dc.getStatus())
                .decidedAt(dc.getDecidedAt())
                .note(dc.getNote())
                .createdAt(dc.getCreatedAt())
                .updatedAt(dc.getUpdatedAt());

        // For CLAIM targets: populate medicine, strength, quantity, prescription files/dates, and patient alias ONLY (zero patient PII)
        if (dc.getTargetType() == DoctorConfirmationTargetType.CLAIM) {
            Optional<Claim> claimOpt = claimRepository.findById(dc.getTargetId());
            if (claimOpt.isPresent()) {
                Claim c = claimOpt.get();
                builder.medicineName(c.getListing().getCatalog().getDisplayName());
                String strength = c.getListing().getCatalog().isCombination() ?
                        c.getListing().getStrengthLabel() :
                        c.getListing().getStrengthValue() + " " + c.getListing().getStrengthUnit();
                builder.strength(strength);
                builder.quantity(c.getQuantityRequested());
                builder.patientPublicAlias(c.getPatient().getPublicAlias());

                Prescription rx = c.getPrescriptionItem() != null ? c.getPrescriptionItem().getPrescription() : null;
                if (rx != null) {
                    builder.prescriptionIssuedDate(rx.getIssuedDate());
                    builder.prescriptionValidUntil(rx.getValidUntil());
                    builder.prescriptionUrgent(rx.isUrgent());
                    List<UUID> fileIds = rx.getFiles().stream()
                            .map(pf -> pf.getFileId())
                            .toList();
                    builder.fileIds(fileIds);
                }
            }
        } else if (dc.getTargetType() == DoctorConfirmationTargetType.PRESCRIPTION) {
            // For PRESCRIPTION targets: populate prescription files, items, dates, and patient alias ONLY (zero patient PII)
            Optional<Prescription> rxOpt = prescriptionRepository.findById(dc.getTargetId());
            if (rxOpt.isPresent()) {
                Prescription rx = rxOpt.get();
                userRepository.findById(rx.getPatientId())
                        .map(User::getPublicAlias)
                        .ifPresent(builder::patientPublicAlias);

                builder.prescriptionIssuedDate(rx.getIssuedDate());
                builder.prescriptionValidUntil(rx.getValidUntil());
                builder.prescriptionUrgent(rx.isUrgent());

                List<UUID> fileIds = rx.getFiles().stream()
                        .map(pf -> pf.getFileId())
                        .toList();
                builder.fileIds(fileIds);

                List<PrescriptionItemResponse> items = rx.getItems().stream()
                        .map(item -> {
                            String genericName = catalogRepository.findById(item.getCatalogId())
                                    .map(MedicineCatalog::getDisplayName)
                                    .orElse("Unknown Medicine");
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
                        })
                        .toList();
                builder.prescriptionItems(items);

                if (!items.isEmpty()) {
                    PrescriptionItemResponse first = items.get(0);
                    builder.medicineName(first.getGenericName());
                    String strength = (first.getStrengthLabel() != null && !first.getStrengthLabel().isBlank())
                            ? first.getStrengthLabel()
                            : (first.getStrengthValue() != null ? first.getStrengthValue().stripTrailingZeros().toPlainString() + " " + first.getStrengthUnit() : null);
                    builder.strength(strength);
                    builder.quantity(first.getQuantity());
                }
            }
        }

        return builder.build();
    }
}
