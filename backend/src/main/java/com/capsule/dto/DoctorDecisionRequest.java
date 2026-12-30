package com.capsule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Doctor decision on confirmation request")
public class DoctorDecisionRequest {

    private String note;
}
