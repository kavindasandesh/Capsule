import 'package:flutter/foundation.dart';

/// Notification category/type matching business events.
enum NotificationType {
  prescriptionVerified,
  prescriptionRejected,
  claimSubmitted,
  claimApproved,
  claimHandoverReady,
  claimCompleted,
  listingMatched,
  listingApproved,
  accountVerified,
  general;

  String get label {
    switch (this) {
      case NotificationType.prescriptionVerified:
        return 'Prescription Verified';
      case NotificationType.prescriptionRejected:
        return 'Prescription Needs Attention';
      case NotificationType.claimSubmitted:
        return 'Claim Request Received';
      case NotificationType.claimApproved:
        return 'Claim Approved';
      case NotificationType.claimHandoverReady:
        return 'Handover Arranged';
      case NotificationType.claimCompleted:
        return 'Claim Completed';
      case NotificationType.listingMatched:
        return 'Medicine Match Found';
      case NotificationType.listingApproved:
        return 'Listing Approved';
      case NotificationType.accountVerified:
        return 'Account Verified';
      case NotificationType.general:
        return 'Notification';
    }
  }

  static NotificationType fromString(String? value) {
    if (value == null) return NotificationType.general;
    final upper = value.toUpperCase().replaceAll('-', '_').trim();
    switch (upper) {
      case 'PRESCRIPTION_APPROVED':
      case 'PRESCRIPTION_VERIFIED':
      case 'CONFIRMATION_REQUESTED':
      case 'CONFIRMATION_DECIDED':
        return NotificationType.prescriptionVerified;
      case 'PRESCRIPTION_REJECTED':
        return NotificationType.prescriptionRejected;
      case 'CLAIM_REQUESTED':
      case 'CLAIM_SUBMITTED':
        return NotificationType.claimSubmitted;
      case 'CLAIM_APPROVED':
        return NotificationType.claimApproved;
      case 'HANDOVER_ARRANGED':
      case 'HANDOVER_CONFIRMED_BY_OTHER':
      case 'CLAIM_HANDOVER_READY':
        return NotificationType.claimHandoverReady;
      case 'CLAIM_COMPLETED':
        return NotificationType.claimCompleted;
      case 'LISTING_MATCHED':
        return NotificationType.listingMatched;
      case 'LISTING_APPROVED':
      case 'LISTING_REJECTED':
      case 'LISTING_EXPIRED':
        return NotificationType.listingApproved;
      case 'USER_APPROVED':
      case 'USER_REJECTED':
      case 'USER_BLOCKED':
      case 'USER_UNBLOCKED':
      case 'ACCOUNT_VERIFIED':
        return NotificationType.accountVerified;
      default:
        final stripped = upper.replaceAll('_', '');
        return NotificationType.values.firstWhere(
          (t) => t.name.toUpperCase() == stripped,
          orElse: () => NotificationType.general,
        );
    }
  }
}

/// Model representing an in-app notification.
@immutable
class NotificationModel {
  final String id;
  final String title;
  final String body;
  final DateTime timestamp;
  final bool isRead;
  final NotificationType type;
  final String? targetId;
  final String? route;

  const NotificationModel({
    required this.id,
    required this.title,
    required this.body,
    required this.timestamp,
    this.isRead = false,
    this.type = NotificationType.general,
    this.targetId,
    this.route,
  });

  NotificationModel copyWith({
    String? id,
    String? title,
    String? body,
    DateTime? timestamp,
    bool? isRead,
    NotificationType? type,
    String? targetId,
    String? route,
  }) {
    return NotificationModel(
      id: id ?? this.id,
      title: title ?? this.title,
      body: body ?? this.body,
      timestamp: timestamp ?? this.timestamp,
      isRead: isRead ?? this.isRead,
      type: type ?? this.type,
      targetId: targetId ?? this.targetId,
      route: route ?? this.route,
    );
  }

  factory NotificationModel.fromJson(Map<String, dynamic> json) {
    final rawTime = json['timestamp'] ?? json['createdAt'];
    final parsedRead = (json['isRead'] as bool?) ??
        (json['read'] as bool?) ??
        (json['readAt'] != null);
    return NotificationModel(
      id: json['id']?.toString() ?? '',
      title: json['title']?.toString() ?? '',
      body: json['body']?.toString() ?? json['message']?.toString() ?? '',
      timestamp: rawTime != null
          ? DateTime.tryParse(rawTime.toString()) ?? DateTime.now()
          : DateTime.now(),
      isRead: parsedRead,
      type: NotificationType.fromString(json['type']?.toString()),
      targetId: json['targetId']?.toString() ?? json['referenceId']?.toString(),
      route: json['route']?.toString(),
    );
  }

  Map<String, dynamic> toJson() {
    return {
      'id': id,
      'title': title,
      'body': body,
      'timestamp': timestamp.toIso8601String(),
      'isRead': isRead,
      'type': type.name,
      if (targetId != null) 'targetId': targetId,
      if (route != null) 'route': route,
    };
  }
}

/// Backward compatibility alias
typedef AppNotification = NotificationModel;
