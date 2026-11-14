package com.capsule.dto;

import com.capsule.domain.DosageForm;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to update listing details")
public class UpdateListingRequest {

    private String priceNote;

    private Boolean packagingSealed;

    private String storageNote;

    private LocalDate expiryDate;

    private String batchNumber;

    private BigDecimal strengthValue;

    private String strengthUnit;

    private String strengthLabel;

    private DosageForm dosageForm;

    private Integer quantityTotal;
}
