package com.capsule.dto;

import lombok.*;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HandoversSummaryReport {
    private Map<String, Long> claimsByStatus;
    private List<DailyCount> completedPerDay;
    private Map<String, Long> quantityHandedOverByCategory;
    private List<StuckClaimItem> stuckClaims;
}
