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
public class UserReportResponse {
    private UUID id;
    private ReportType reportType;
    private UUID listingId;
    private UUID claimId;
    private String description;
    private ReportStatus status;
    private Instant createdAt;
}
