package com.capsule.service;

import com.capsule.domain.DeviceToken;
import com.capsule.domain.Notification;
import com.capsule.dto.NotificationResponse;
import com.capsule.dto.PageResponse;
import com.capsule.dto.RegisterDeviceTokenRequest;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.DeviceTokenRepository;
import com.capsule.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public Notification create(UUID userId, String type, String title, String message, UUID referenceId) {
        Notification notification = Notification.builder()
                .userId(userId)
                .type(type)
                .title(title)
                .message(message)
                .referenceId(referenceId)
                .build();

        Notification saved = notificationRepository.save(notification);

        // Publish event for after-commit external delivery (stubs)
        eventPublisher.publishEvent(new NotificationDispatchedEvent(userId, type, title, message, referenceId));

        return saved;
    }

    // Alias for existing callers if any
    @Transactional
    public Notification notifyUser(UUID userId, String title, String message, String type, UUID referenceId) {
        return create(userId, type, title, message, referenceId);
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getUserNotifications(UUID userId, boolean unreadOnly, Pageable pageable) {
        Page<Notification> page;
        if (unreadOnly) {
            page = notificationRepository.findByUserIdAndReadAtIsNullOrderByCreatedAtDesc(userId, pageable);
        } else {
            page = notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        }
        return PageResponse.of(page.map(this::mapToResponse));
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(UUID userId) {
        return notificationRepository.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public NotificationResponse markAsRead(UUID notificationId, UUID userId) {
        Notification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));

        if (notification.getReadAt() == null) {
            notification.setReadAt(Instant.now());
            notification = notificationRepository.save(notification);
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

    @Transactional
    public void deleteDeviceToken(UUID tokenId, UUID userId) {
        DeviceToken token = deviceTokenRepository.findById(tokenId)
                .orElseThrow(() -> new ResourceNotFoundException("Device token not found: " + tokenId));

        if (!token.getUserId().equals(userId)) {
            throw new ResourceNotFoundException("Device token not found: " + tokenId);
        }

        deviceTokenRepository.delete(token);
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
