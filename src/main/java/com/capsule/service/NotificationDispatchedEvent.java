package com.capsule.service;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.UUID;

@Getter
@AllArgsConstructor
public class NotificationDispatchedEvent {
    private final UUID userId;
    private final String type;
    private final String title;
    private final String message;
    private final UUID referenceId;
}
