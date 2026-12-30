import '../models/notification_model.dart';
import 'notification_repository.dart';

/// Offline mock implementation of [NotificationRepository].
class MockNotificationRepository implements NotificationRepository {
  final List<NotificationModel> _items = [
    NotificationModel(
      id: 'notif-1',
      title: 'Prescription Verified',
      body: 'Dr. Sarah Connor confirmed your prescription for Imatinib 400 mg.',
      timestamp: DateTime.now().subtract(const Duration(minutes: 30)),
      type: NotificationType.prescriptionVerified,
    ),
    NotificationModel(
      id: 'notif-2',
      title: 'Claim Approved',
      body:
          'Your claim #CP-1042 for Imatinib 400 mg was approved by admin. Pickup at Lanka Care Pharmacy.',
      timestamp: DateTime.now().subtract(const Duration(hours: 3)),
      type: NotificationType.claimApproved,
    ),
    NotificationModel(
      id: 'notif-3',
      title: 'Medicine Match Found',
      body: 'Patient #P-7731 requested the Imatinib 400 mg you listed.',
      timestamp: DateTime.now().subtract(const Duration(days: 1)),
      type: NotificationType.listingMatched,
      isRead: true,
    ),
  ];

  @override
  Future<List<NotificationModel>> getNotifications({bool unreadOnly = false}) async {
    if (unreadOnly) {
      return _items.where((n) => !n.isRead).toList();
    }
    return List.of(_items);
  }

  @override
  Future<void> markAsRead(String id) async {
    final idx = _items.indexWhere((n) => n.id == id);
    if (idx != -1) {
      _items[idx] = _items[idx].copyWith(isRead: true);
    }
  }

  @override
  Future<void> markAllAsRead() async {
    for (var i = 0; i < _items.length; i++) {
      _items[i] = _items[i].copyWith(isRead: true);
    }
  }
}
