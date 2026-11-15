package com.capsule.service;

import com.capsule.domain.Claim;
import com.capsule.domain.DoctorConfirmation;
import com.capsule.domain.DoctorConfirmationStatus;
import com.capsule.domain.DoctorConfirmationTargetType;
import com.capsule.dto.DoctorConfirmationResponse;
import com.capsule.dto.PageResponse;
import com.capsule.exception.BadRequestException;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.ClaimRepository;
import com.capsule.repository.DoctorConfirmationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DoctorConfirmationService {

    private final DoctorConfirmationRepository confirmationRepository;
    private final ClaimRepository claimRepository;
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

        // For CLAIM targets: populate medicine, strength, quantity, and patient alias ONLY (zero patient PII)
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
            }
        }

        return builder.build();
    }
}
