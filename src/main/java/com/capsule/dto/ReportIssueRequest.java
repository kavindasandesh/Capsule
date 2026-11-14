package com.capsule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to report an issue encountered during medicine handover")
public class ReportIssueRequest {

    @NotBlank(message = "Issue description is required")
    private String issueNote;
}
