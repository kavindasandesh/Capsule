package com.capsule.dto;

import lombok.*;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StuckClaimItem {
    private UUID claimId;
    private long ageHours;
}
