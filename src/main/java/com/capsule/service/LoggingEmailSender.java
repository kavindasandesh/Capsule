package com.capsule.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class LoggingEmailSender implements EmailSender {

    @Override
    public void sendEmail(String toEmail, String subject, String body) {
        log.info("[EMAIL STUB] Sending email to {}: subject='{}', body='{}'", toEmail, subject, body);
    }
}
