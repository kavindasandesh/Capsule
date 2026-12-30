package com.capsule.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Slf4j
@Service
public class LoggingFcmPushSender implements FcmPushSender {

    @Override
    public void sendPush(UUID userId, String type) {
        log.info("[FCM STUB] Dispatched push notification of type='{}'", type);
    }
}
