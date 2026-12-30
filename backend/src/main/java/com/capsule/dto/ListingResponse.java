package com.capsule.dto;

import com.capsule.domain.DosageForm;
import com.capsule.domain.DonorType;
import com.capsule.domain.ListingStatus;
import com.capsule.domain.ListingType;
import com.capsule.domain.QuantityUnit;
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
@Schema(description = "Listing response DTO")
public class ListingResponse {

    private UUID id;
    private UUID donorId;
    private DonorType donorType;
    private UUID catalogId;
    private String catalogCode;
    private String medicineName;
    private String handlingClass;
    private String nmraStatus;
    private boolean nmraWarning;
    private BigDecimal strengthValue;
    private String strengthUnit;
    private String strengthLabel;
    private DosageForm dosageForm;
    private int quantityTotal;
    private int quantityReserved;
    private int quantityHandedOver;
    private int quantityAvailable;
    private QuantityUnit quantityUnit;
    private String batchNumber;
    private LocalDate expiryDate;
    private ListingType listingType;
    private String priceNote;
    private boolean packagingSealed;
    private String storageNote;
    private ListingStatus status;
    private String rejectionReason;
    private boolean specialRiskVerified;
    private UUID specialRiskVerifiedBy;
    private Instant specialRiskVerifiedAt;
    private UUID verifiedBy;
    private Instant verifiedAt;
    private int version;
    private List<UUID> photoFileIds;
    private OcrResultResponse ocrResult;
    private Instant createdAt;
    private Instant updatedAt;
}
