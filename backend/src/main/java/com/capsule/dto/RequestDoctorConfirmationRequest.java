package com.capsule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to initiate doctor confirmation for a prescription or claim")
public class RequestDoctorConfirmationRequest {

    @NotNull(message = "Doctor ID is required")
    private UUID doctorId;

    private String note;
}
