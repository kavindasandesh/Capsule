package com.capsule.dto;

import com.capsule.domain.DoctorConfirmationStatus;
import com.capsule.domain.DoctorConfirmationTargetType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.time.Instant;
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

    // Extended clinical fields for CLAIM targets (patient alias only, zero PII)
    private String medicineName;
    private String strength;
    private Integer quantity;
    private String patientPublicAlias;

    private Instant createdAt;
    private Instant updatedAt;
}
