package com.capsule.dto;

import lombok.*;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ListingsSummaryReport {
    private Map<String, Long> countsByStatus;
    private Map<String, Long> countsByHandlingClass;
    private long approvedExpiringWithin30Days;
    private long approvedExpiringWithin60Days;
    private long approvedExpiringWithin90Days;
    private long expiredInRange;
}
