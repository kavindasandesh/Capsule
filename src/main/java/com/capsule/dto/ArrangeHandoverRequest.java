package com.capsule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request by administrator to arrange medicine handover between donor and patient")
public class ArrangeHandoverRequest {

    @NotBlank(message = "Handover note is required")
    private String handoverNote;
}
