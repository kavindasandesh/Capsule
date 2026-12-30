package com.capsule.dto;

import com.capsule.domain.ClaimStatus;
import com.capsule.domain.DonorType;
import com.capsule.domain.DosageForm;
import com.capsule.domain.QuantityUnit;
import com.capsule.domain.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Detailed claim response for patient and administrator (strictly no donor personal name/PII)")
public class ClaimResponse {

    private UUID id;
    private UUID prescriptionItemId;
    private UUID prescriptionId;
    private UUID listingId;
    private UUID patientId;
    private String patientPublicAlias;
    private UUID donorId;
    private DonorType donorType;
    private String donorDistrict;
    private String pharmacyName;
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
    private String issueReason;
    private UUID issueReportedBy;
    private Instant issueReportedAt;
    private String cancelReason;
    private UUID cancelledBy;
    private Instant cancelledAt;

    // Both sides context for admin & detail views
    private String prescriptionStatus;
    private LocalDate prescriptionValidUntil;
    private Boolean prescriptionUrgent;
    private VerificationStatus donorVerificationStatus;
    private Boolean donorBlocked;
    private List<String> warnings;

    private Instant createdAt;
    private Instant updatedAt;
}
