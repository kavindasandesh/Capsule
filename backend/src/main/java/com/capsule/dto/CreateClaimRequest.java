package com.capsule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.*;

import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to claim an available medicine listing against a prescription item")
public class CreateClaimRequest {

    @NotNull(message = "Prescription item ID is required")
    private UUID prescriptionItemId;

    @NotNull(message = "Listing ID is required")
    private UUID listingId;

    @Positive(message = "Quantity requested must be greater than zero")
    private int quantityRequested;
}
