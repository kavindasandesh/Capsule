package com.capsule.dto;

import com.capsule.domain.ReportStatus;
import com.capsule.domain.ReportType;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminReportResponse {
    private UUID id;
    private ReportType reportType;
    private UUID reporterId;
    private String reporterEmail;
    private String reporterFullName;
    private UUID reportedUserId;
    private String reportedUserEmail;
    private String reportedUserFullName;
    private UUID reportedListingId;
    private UUID claimId;
    private String description;
    private ReportStatus status;
    private UUID reviewedBy;
    private String resolutionNote;
    private Instant createdAt;
    private Instant updatedAt;
}
