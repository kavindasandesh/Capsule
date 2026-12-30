import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import '../../../core/router/app_router.dart';
import '../../../core/theme/app_colors.dart';
import '../../../data/models/user_model.dart';
import '../../auth/controllers/auth_controller.dart';
import '../controllers/notifications_controller.dart';

/// Alerts Screen matching the Prototype Bottom Nav & Design System.
class NotificationsScreen extends StatefulWidget {
  const NotificationsScreen({super.key});

  @override
  State<NotificationsScreen> createState() => _NotificationsScreenState();
}

class _NotificationsScreenState extends State<NotificationsScreen> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) {
        context.read<NotificationsController>().loadNotifications();
      }
    });
  }

  void _handleNotificationTap(
    BuildContext context,
    NotificationModel item,
    NotificationsController controller,
  ) {
    controller.markAsRead(item.id);

    final auth = context.read<AuthController>();
    final role = auth.currentUser?.activeRole;

    switch (item.type) {
      case NotificationType.listingMatched:
        context.push(AppRoutes.smartMatches);
        break;
      case NotificationType.claimSubmitted:
      case NotificationType.claimApproved:
      case NotificationType.claimHandoverReady:
      case NotificationType.claimCompleted:
        if (role == UserRole.donor || role == UserRole.pharmacy) {
          context.push(AppRoutes.donorHome);
        } else {
          context.push(AppRoutes.patientHome);
        }
        break;
      case NotificationType.prescriptionVerified:
      case NotificationType.prescriptionRejected:
        if (role == UserRole.doctor) {
          context.push(AppRoutes.doctorHome);
        } else {
          context.push(AppRoutes.patientHome);
        }
        break;
      case NotificationType.listingApproved:
        context.push(AppRoutes.donorHome);
        break;
      case NotificationType.accountVerified:
      case NotificationType.general:
        break;
    }
  }

  @override
  Widget build(BuildContext context) {
    final controller = context.watch<NotificationsController>();
    final notifications = controller.notifications;

    return Scaffold(
      backgroundColor: Colors.white,
      appBar: AppBar(
        title: const Text(
          'Notifications',
          style: TextStyle(
            fontFamily: 'PlusJakartaSans',
            fontSize: 18,
            fontWeight: FontWeight.w700,
            color: AppColors.textPrimaryLight,
          ),
        ),
        actions: [
          if (controller.unreadCount > 0)
            TextButton(
              onPressed: () => controller.markAllAsRead(),
              child: const Text(
                'Mark all read',
                style: TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontSize: 13,
                  fontWeight: FontWeight.w600,
                  color: AppColors.primary,
                ),
              ),
            ),
        ],
        backgroundColor: Colors.white,
      ),
      body: RefreshIndicator(
        onRefresh: () => controller.loadNotifications(),
        child: controller.isLoading && notifications.isEmpty
            ? const Center(child: CircularProgressIndicator())
            : notifications.isEmpty
                ? ListView(
                    children: const [
                      SizedBox(height: 120),
                      Center(
                        child: Text(
                          'No notifications yet',
                          style: TextStyle(
                            fontFamily: 'PlusJakartaSans',
                            color: AppColors.textSecondaryLight,
                          ),
                        ),
                      ),
                    ],
                  )
                : ListView.separated(
              padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 12),
              itemCount: notifications.length,
              separatorBuilder: (_, _) =>
                  const Divider(height: 1, color: AppColors.borderLight),
              itemBuilder: (context, index) {
                final item = notifications[index];
                return InkWell(
                  onTap: () => _handleNotificationTap(context, item, controller),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(vertical: 14),
                    child: Row(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Container(
                          padding: const EdgeInsets.all(10),
                          decoration: BoxDecoration(
                            color: item.isRead
                                ? AppColors.surfaceSecondaryLight.withValues(alpha: 0.5)
                                : AppColors.surfaceSecondaryLight,
                            shape: BoxShape.circle,
                          ),
                          child: Icon(
                            item.isRead
                                ? Icons.notifications_none_outlined
                                : Icons.notifications_active,
                            color: item.isRead
                                ? AppColors.textSecondaryLight
                                : AppColors.primary,
                            size: 20,
                          ),
                        ),
                        const SizedBox(width: 14),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                item.title,
                                style: TextStyle(
                                  fontFamily: 'PlusJakartaSans',
                                  fontSize: 14,
                                  fontWeight: item.isRead
                                      ? FontWeight.w600
                                      : FontWeight.w700,
                                  color: AppColors.textPrimaryLight,
                                ),
                              ),
                              const SizedBox(height: 4),
                              Text(
                                item.body,
                                style: const TextStyle(
                                  fontFamily: 'PlusJakartaSans',
                                  fontSize: 12,
                                  color: AppColors.textSecondaryLight,
                                  height: 1.3,
                                ),
                              ),
                            ],
                          ),
                        ),
                        if (!item.isRead)
                          Container(
                            margin: const EdgeInsets.only(top: 4, left: 8),
                            width: 8,
                            height: 8,
                            decoration: const BoxDecoration(
                              color: AppColors.primary,
                              shape: BoxShape.circle,
                            ),
                          ),
                      ],
                    ),
                  ),
                );
              },
            ),
      ),
    );
  }
}
