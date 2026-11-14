package com.capsule.service;

import com.capsule.domain.DeviceToken;
import com.capsule.domain.Notification;
import com.capsule.domain.User;
import com.capsule.dto.NotificationResponse;
import com.capsule.dto.PageResponse;
import com.capsule.dto.RegisterDeviceTokenRequest;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.DeviceTokenRepository;
import com.capsule.repository.NotificationRepository;
import com.capsule.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final UserRepository userRepository;
    private final FcmPushSender fcmPushSender;
    private final EmailSender emailSender;

    @Transactional
    public Notification notifyUser(UUID userId, String title, String message, String type, UUID referenceId) {
        Notification notification = Notification.builder()
                .userId(userId)
                .title(title)
                .message(message)
                .type(type)
                .referenceId(referenceId)
                .build();

        Notification saved = notificationRepository.save(notification);

        // Dispatch via push and email stubs asynchronously or best-effort
        try {
            fcmPushSender.sendPush(userId, title, message, referenceId != null ? Map.of("referenceId", referenceId.toString(), "type", type) : Map.of("type", type));
        } catch (Exception e) {
            log.warn("FCM push failed for user {}: {}", userId, e.getMessage());
        }

        try {
            Optional<User> userOpt = userRepository.findById(userId);
            userOpt.ifPresent(u -> emailSender.sendEmail(u.getEmail(), title, message));
        } catch (Exception e) {
            log.warn("Email notification failed for user {}: {}", userId, e.getMessage());
        }

        return saved;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getUserNotifications(UUID userId, Pageable pageable) {
        Page<Notification> page = notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        return PageResponse.of(page.map(this::mapToResponse));
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(UUID userId) {
        return notificationRepository.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public NotificationResponse markAsRead(UUID notificationId, UUID userId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));

        if (!notification.getUserId().equals(userId)) {
            throw new ResourceNotFoundException("Notification not found: " + notificationId);
        }

        if (notification.getReadAt() == null) {
            notification.setReadAt(Instant.now());
            notificationRepository.save(notification);
        }

        return mapToResponse(notification);
    }

    @Transactional
    public void markAllAsRead(UUID userId) {
        notificationRepository.markAllAsRead(userId);
    }

    @Transactional
    public void registerDeviceToken(UUID userId, RegisterDeviceTokenRequest request) {
        Optional<DeviceToken> existing = deviceTokenRepository.findByUserIdAndToken(userId, request.getToken());
        if (existing.isPresent()) {
            DeviceToken token = existing.get();
            token.setPlatform(request.getPlatform());
            deviceTokenRepository.save(token);
        } else {
            DeviceToken token = DeviceToken.builder()
                    .userId(userId)
                    .token(request.getToken())
                    .platform(request.getPlatform())
                    .build();
            deviceTokenRepository.save(token);
        }
    }

    public NotificationResponse mapToResponse(Notification n) {
        return NotificationResponse.builder()
                .id(n.getId())
                .title(n.getTitle())
                .message(n.getMessage())
                .type(n.getType())
                .referenceId(n.getReferenceId())
                .readAt(n.getReadAt())
                .createdAt(n.getCreatedAt())
                .build();
    }
}
