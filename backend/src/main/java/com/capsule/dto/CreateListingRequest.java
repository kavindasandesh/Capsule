package com.capsule.dto;

import com.capsule.domain.DosageForm;
import com.capsule.domain.ListingType;
import com.capsule.domain.QuantityUnit;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to create a new medicine listing with photos")
public class CreateListingRequest {

    @NotNull(message = "Catalog ID is required")
    private UUID catalogId;

    @DecimalMin(value = "0.0", inclusive = false, message = "strength_value must be strictly positive")
    private BigDecimal strengthValue;

    private String strengthUnit;

    private String strengthLabel;

    @NotNull(message = "Dosage form is required")
    private DosageForm dosageForm;

    @NotNull(message = "Quantity total is required")
    @Min(value = 1, message = "quantity_total must be at least 1")
    private Integer quantityTotal;

    @NotNull(message = "Quantity unit is required")
    private QuantityUnit quantityUnit;

    private String batchNumber;

    @NotNull(message = "Expiry date is required")
    private LocalDate expiryDate;

    @NotNull(message = "Listing type is required (DONATE or FAIR_PRICE)")
    private ListingType listingType;

    private String priceNote;

    @Builder.Default
    private Boolean packagingSealed = true;

    private String storageNote;

    @NotEmpty(message = "At least 1 photo is required")
    @Size(min = 1, max = 5, message = "Listing must have between 1 and 5 photos")
    private List<UUID> photoFileIds;
}
