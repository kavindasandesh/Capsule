package com.capsule.service;

import java.util.Map;
import java.util.UUID;

public interface FcmPushSender {
    void sendPush(UUID userId, String type);
    default void sendPush(UUID userId, String title, String body, Map<String, String> data) {
        String type = data != null ? data.getOrDefault("type", "GENERAL") : "GENERAL";
        sendPush(userId, type);
    }
}
