package com.capsule.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Consistent API error response structure")
public class ErrorResponse {

    @Schema(description = "Error timestamp in UTC")
    private OffsetDateTime timestamp;

    @Schema(description = "HTTP status code", example = "400")
    private int status;

    @Schema(description = "HTTP error title", example = "Bad Request")
    private String error;

    @Schema(description = "Detailed error message", example = "Validation failed for request payload")
    private String message;

    @Schema(description = "Request URI path", example = "/api/v1/auth/register")
    private String path;

    @Schema(description = "Field-level validation error map (if applicable)")
    private Map<String, String> validationErrors;
}
