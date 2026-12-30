package com.capsule.dto;

import com.capsule.domain.DosageForm;
import com.capsule.domain.QuantityUnit;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "A single item in a prescription request")
public class PrescriptionItemRequest {

    @NotNull(message = "catalog_id is required")
    @Schema(description = "Medicine catalog entry UUID")
    private UUID catalogId;

    @Schema(description = "Strength value (normalized by backend; use with strengthUnit)")
    private BigDecimal strengthValue;

    @Schema(description = "Input strength unit: g, mg, mcg, ml, mg/ml, mcg/ml, IU, IU/ml, units, units/ml")
    private String strengthUnit;

    @Schema(description = "Strength label for combination products (lowercase, no spaces)")
    private String strengthLabel;

    @NotNull(message = "dosage_form is required")
    @Schema(description = "Dosage form")
    private DosageForm dosageForm;

    @Min(value = 1, message = "quantity must be at least 1")
    @Schema(description = "Quantity (count of quantity_unit)")
    private int quantity;

    @NotNull(message = "quantity_unit is required")
    @Schema(description = "Unit for quantity (TABLET, CAPSULE, VIAL, PEN, BOTTLE, SACHET, AMPOULE, OTHER)")
    private QuantityUnit quantityUnit;
}
