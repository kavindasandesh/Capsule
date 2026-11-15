package com.capsule.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResolveReportRequest {

    @NotNull(message = "action is required")
    private String action; // DISMISS | RESOLVE_NO_ACTION | BLOCK_USER | REJECT_LISTING

    @NotBlank(message = "note is required")
    private String note;
}
