package com.capsule.dto;

import com.capsule.domain.DosageForm;
import com.capsule.domain.QuantityUnit;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@Schema(description = "A single prescription item in a response")
public class PrescriptionItemResponse {
    private UUID id;
    private UUID catalogId;
    private String genericName;
    private BigDecimal strengthValue;
    private String strengthUnit;
    private String strengthLabel;
    private DosageForm dosageForm;
    private int quantity;
    private QuantityUnit quantityUnit;
}
