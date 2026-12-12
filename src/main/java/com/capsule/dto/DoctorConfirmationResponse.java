package com.capsule.dto;

import com.capsule.domain.DoctorConfirmationStatus;
import com.capsule.domain.DoctorConfirmationTargetType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Doctor confirmation response with clinical details")
public class DoctorConfirmationResponse {

    private UUID id;
    private DoctorConfirmationTargetType targetType;
    private UUID targetId;
    private UUID requestedById;
    private UUID doctorId;
    private String doctorName;
    private String doctorCouncilRegNo;
    private DoctorConfirmationStatus status;
    private Instant decidedAt;
    private String note;

    // Extended clinical fields (patient alias only, zero PII)
    private String medicineName;
    private String strength;
    private Integer quantity;
    private String patientPublicAlias;

    // Extended prescription review fields for PRESCRIPTION targets
    private List<UUID> fileIds;
    private List<PrescriptionItemResponse> prescriptionItems;
    private LocalDate prescriptionIssuedDate;
    private LocalDate prescriptionValidUntil;
    private Boolean prescriptionUrgent;

    private Instant createdAt;
    private Instant updatedAt;
}
