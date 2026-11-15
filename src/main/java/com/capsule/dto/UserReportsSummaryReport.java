package com.capsule.dto;

import lombok.*;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserReportsSummaryReport {
    private Map<String, Long> countsByStatus;
    private Map<String, Long> countsByType;
    private long openCount;
    private Double averageHoursToResolve;
}
