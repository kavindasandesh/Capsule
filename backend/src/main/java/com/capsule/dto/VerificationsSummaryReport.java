package com.capsule.dto;

import lombok.*;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VerificationsSummaryReport {
    private Map<String, Long> usersByStatus;
    private Map<String, Long> prescriptionsByStatus;
    private Map<String, Long> listingsByStatus;
    private List<DailyCount> approvedPerDay;
    private List<DailyCount> rejectedPerDay;
    private Double averageHoursToVerifyUsers;
    private Double averageHoursToVerifyPrescriptions;
    private Double averageHoursToVerifyListings;
    private Map<String, Long> currentPendingCounts;
    private Double oldestPendingUserAgeHours;
    private Double oldestPendingPrescriptionAgeHours;
    private Double oldestPendingListingAgeHours;
}
