import 'package:flutter/foundation.dart';
import '../../../core/network/api_error.dart';
import '../../../data/models/notification_model.dart';
import '../../../data/repositories/mock_notification_repository.dart';
import '../../../data/repositories/notification_repository.dart';

export '../../../data/models/notification_model.dart'
    show NotificationModel, AppNotification, NotificationType;

/// Controller managing in-app notifications backed by [NotificationRepository].
class NotificationsController extends ChangeNotifier {
  final NotificationRepository _repository;

  NotificationsController({NotificationRepository? notificationRepository})
      : _repository = notificationRepository ?? MockNotificationRepository() {
    if (_repository is MockNotificationRepository) {
      // Preserve immediate mock items on first frame for offline mode / tests
      loadNotifications();
    }
  }

  List<NotificationModel> _notifications = [];
  bool _isLoading = false;
  String? _errorMessage;

  List<NotificationModel> get notifications => List.unmodifiable(_notifications);
  int get unreadCount => _notifications.where((n) => !n.isRead).length;
  bool get isLoading => _isLoading;
  String? get errorMessage => _errorMessage;

  Future<void> loadNotifications({bool unreadOnly = false}) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      _notifications = await _repository.getNotifications(unreadOnly: unreadOnly);
    } catch (e) {
      _errorMessage = e is ApiError ? e.message : e.toString();
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<void> markAllAsRead() async {
    _notifications = _notifications.map((n) => n.copyWith(isRead: true)).toList();
    notifyListeners();
    try {
      await _repository.markAllAsRead();
    } catch (_) {}
  }

  Future<void> markAsRead(String id) async {
    final index = _notifications.indexWhere((n) => n.id == id);
    if (index != -1) {
      _notifications[index] = _notifications[index].copyWith(isRead: true);
      notifyListeners();
    }
    try {
      await _repository.markAsRead(id);
    } catch (_) {}
  }

  void addNotification(NotificationModel notification) {
    _notifications.insert(0, notification);
    notifyListeners();
  }
}
