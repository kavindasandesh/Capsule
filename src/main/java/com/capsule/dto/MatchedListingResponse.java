package com.capsule.dto;

import com.capsule.domain.DonorType;
import com.capsule.domain.DosageForm;
import com.capsule.domain.ListingType;
import com.capsule.domain.QuantityUnit;
import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(description = "Matched candidate listing response for a prescription item (strictly no donor PII)")
public class MatchedListingResponse {

    private UUID listingId;
    private UUID catalogId;
    private String catalogCode;
    private String medicineName;
    private String handlingClass;
    private DosageForm dosageForm;
    private BigDecimal strengthValue;
    private String strengthUnit;
    private String strengthLabel;
    private int quantityAvailable;
    private int quantityTotal;
    private QuantityUnit quantityUnit;
    private String batchNumber;
    private LocalDate expiryDate;
    private ListingType listingType;
    private String priceNote;
    private boolean packagingSealed;
    private String storageNote;
    private DonorType donorType;
    private String donorDistrict;
    private String pharmacyName;
    private Double distanceKm;
    private boolean coversPrescribedQuantity;
    private List<UUID> photoFileIds;

    public int getUnreservedQuantity() {
        return quantityAvailable;
    }

    public void setUnreservedQuantity(int unreservedQuantity) {
        this.quantityAvailable = unreservedQuantity;
    }
}
