package com.capsule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Audit log entry response")
public class AuditLogResponse {

    private UUID id;
    private UUID adminId;
    private String action;
    private String entityType;
    private UUID entityId;
    private String details;
    private Instant createdAt;
}
