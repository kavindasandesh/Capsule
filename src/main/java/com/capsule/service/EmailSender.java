package com.capsule.service;

public interface EmailSender {
    void sendEmail(String toEmail, String type);
    default void sendEmail(String toEmail, String subject, String body) {
        sendEmail(toEmail, "GENERAL");
    }
}
