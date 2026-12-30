package com.capsule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Admin request to resolve a reported issue on a claim (CANCEL or RESUME)")
public class ResolveIssueRequest {

    @NotBlank(message = "Action is required (CANCEL or RESUME)")
    private String action;

    @NotBlank(message = "Reason is required")
    private String reason;
}
