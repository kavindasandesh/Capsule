package com.capsule.service;

import com.capsule.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationDispatchListener {

    private final FcmPushSender fcmPushSender;
    private final EmailSender emailSender;
    private final UserRepository userRepository;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onNotificationDispatched(NotificationDispatchedEvent event) {
        try {
            fcmPushSender.sendPush(event.getUserId(), event.getType());
        } catch (Exception e) {
            log.warn("FCM push sender failed for type {}: {}", event.getType(), e.getMessage());
        }

        try {
            userRepository.findById(event.getUserId()).ifPresent(user ->
                    emailSender.sendEmail(user.getEmail(), event.getType())
            );
        } catch (Exception e) {
            log.warn("Email sender failed for type {}: {}", event.getType(), e.getMessage());
        }
    }
}
