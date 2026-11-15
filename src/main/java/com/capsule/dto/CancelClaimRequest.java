package com.capsule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Optional reason when cancelling a claim")
public class CancelClaimRequest {

    private String reason;
}
