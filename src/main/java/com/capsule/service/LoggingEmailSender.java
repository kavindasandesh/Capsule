package com.capsule.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class LoggingEmailSender implements EmailSender {

    @Override
    public void sendEmail(String toEmail, String type) {
        log.info("[EMAIL STUB] Dispatched email notification of type='{}'", type);
    }
}
