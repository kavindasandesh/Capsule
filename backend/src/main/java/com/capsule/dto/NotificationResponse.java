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
@Schema(description = "In-app notification response")
public class NotificationResponse {

    private UUID id;
    private String title;
    private String message;
    private String type;
    private UUID referenceId;
    private Instant readAt;
    private Instant createdAt;
}
