package com.capsule.dto;

import com.capsule.domain.ClaimStatus;
import com.capsule.domain.DosageForm;
import com.capsule.domain.QuantityUnit;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Detailed claim response for patient and administrator")
public class ClaimResponse {

    private UUID id;
    private UUID prescriptionItemId;
    private UUID prescriptionId;
    private UUID listingId;
    private UUID patientId;
    private String patientPublicAlias;
    private UUID donorId;
    private String donorName;
    private String medicineName;
    private String catalogCode;
    private String handlingClass;
    private DosageForm dosageForm;
    private BigDecimal strengthValue;
    private String strengthUnit;
    private String strengthLabel;
    private int quantityRequested;
    private QuantityUnit quantityUnit;
    private ClaimStatus status;
    private UUID adminId;
    private String decisionReason;
    private Instant handoverArrangedAt;
    private String handoverNote;
    private Instant patientConfirmedAt;
    private Instant donorConfirmedAt;
    private String doctorConfirmationStatus;
    private Instant createdAt;
    private Instant updatedAt;
}
