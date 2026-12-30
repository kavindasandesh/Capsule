package com.capsule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Prescription details response")
public class PrescriptionResponse {

    private UUID id;
    private UUID patientId;
    private String status;
    private String rejectionReason;
    private LocalDate issuedDate;
    private LocalDate validUntil;
    private boolean urgent;
    private UUID verifiedBy;
    private Instant verifiedAt;
    private List<UUID> fileIds;
    private List<PrescriptionItemResponse> items;
    private OcrResultResponse ocrResult;
    private Instant createdAt;
}
