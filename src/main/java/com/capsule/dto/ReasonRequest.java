package com.capsule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request carrying a mandatory reason for administrative rejection or account blocking")
public class ReasonRequest {

    @NotBlank(message = "Reason is required")
    private String reason;
}
