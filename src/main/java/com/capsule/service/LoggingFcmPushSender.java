package com.capsule.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class LoggingFcmPushSender implements FcmPushSender {

    @Override
    public void sendPush(UUID userId, String title, String body, Map<String, String> data) {
        log.info("[FCM STUB] Sending push to userId={}: title='{}', body='{}', data={}", userId, title, body, data);
    }
}
