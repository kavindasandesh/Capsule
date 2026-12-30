import '../models/notification_model.dart';

/// Contract for in-app notifications.
abstract class NotificationRepository {
  Future<List<NotificationModel>> getNotifications({bool unreadOnly = false});

  Future<void> markAsRead(String id);

  Future<void> markAllAsRead();
}
