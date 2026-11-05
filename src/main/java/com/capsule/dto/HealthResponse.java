package com.capsule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Health check response payload")
public class HealthResponse {

    @Schema(description = "Service status", example = "UP")
    private String status;

    @Schema(description = "Application name", example = "capsule-backend")
    private String application;

    @Schema(description = "Environment profile active", example = "dev")
    private String profile;

    @Schema(description = "Current server timestamp in ISO-8601 UTC")
    private OffsetDateTime timestamp;
}
