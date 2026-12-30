package com.capsule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Create a new prescription")
public class CreatePrescriptionRequest {

    @NotNull(message = "issued_date is required")
    @Schema(description = "Date the prescription was issued (must not be in the future)")
    private LocalDate issuedDate;

    @Schema(description = "Optional custom expiration date; defaults to issued_date + validity days (180)")
    private LocalDate validUntil;

    @Schema(description = "Flag as urgent to prioritize matching")
    private boolean urgent;

    @NotNull(message = "file_ids are required")
    @Size(min = 1, max = 5, message = "Between 1 and 5 prescription files are required")
    @Schema(description = "1–5 file IDs of PRESCRIPTION-purpose files owned by this patient")
    private List<UUID> fileIds;

    @NotNull(message = "items are required")
    @Size(min = 1, max = 10, message = "Between 1 and 10 prescription items are required")
    @Valid
    @Schema(description = "Prescription line items")
    private List<PrescriptionItemRequest> items;
}
