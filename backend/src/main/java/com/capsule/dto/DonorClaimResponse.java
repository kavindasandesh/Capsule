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
@Schema(description = "Donor view of claim with strict patient privacy masking (public alias only, zero patient PII, no prescription or file ids)")
public class DonorClaimResponse {

    private UUID id;
    private UUID listingId;
    private String patientPublicAlias;
    private String medicineName;
    private String catalogCode;
    private DosageForm dosageForm;
    private BigDecimal strengthValue;
    private String strengthUnit;
    private String strengthLabel;
    private int quantityRequested;
    private QuantityUnit quantityUnit;
    private ClaimStatus status;
    private boolean urgent;
    private String handoverNote;
    private Instant handoverArrangedAt;
    private Instant donorConfirmedAt;
    private Instant createdAt;
}
