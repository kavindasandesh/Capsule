import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';

/// Color-coded pill badge for statuses, roles, and NMRA handling classes.
class StatusBadge extends StatelessWidget {
  final String label;
  final Color? fg;
  final Color? bg;

  const StatusBadge({
    super.key,
    required this.label,
    this.fg,
    this.bg,
  });

  factory StatusBadge.fromStatus(String status) {
    final s = status.toUpperCase();
    return switch (s) {
      'APPROVED' || 'ADMIN_APPROVED' || 'COMPLETED' || 'CONFIRMED' || 'RESOLVED' || 'REGISTERED' || 'ACTIVE' =>
        StatusBadge(label: s.replaceAll('_', ' '), fg: AppColors.success, bg: AppColors.successLight),
      'PENDING' || 'REQUESTED' || 'REVIEWED' || 'OPEN' || 'UNKNOWN' || 'HANDOVER_ARRANGED' =>
        StatusBadge(label: s.replaceAll('_', ' '), fg: AppColors.warning, bg: AppColors.warningLight),
      'REJECTED' || 'ADMIN_REJECTED' || 'BLOCKED' || 'ISSUE_REPORTED' || 'EXPIRED' || 'NOT_REGISTERED' || 'INACTIVE' =>
        StatusBadge(label: s.replaceAll('_', ' '), fg: AppColors.error, bg: AppColors.errorLight),
      'RESERVED' || 'WITHDRAWN' || 'CANCELLED' || 'DISMISSED' =>
        StatusBadge(label: s.replaceAll('_', ' '), fg: AppColors.info, bg: AppColors.infoLight),
      _ => StatusBadge(
          label: s.replaceAll('_', ' '),
          fg: AppColors.textSecondary,
          bg: AppColors.surfaceMuted,
        ),
    };
  }

  factory StatusBadge.handlingClass(String handlingClass) {
    final c = handlingClass.toUpperCase();
    return switch (c) {
      'A' => const StatusBadge(label: 'Class A', fg: AppColors.success, bg: AppColors.successLight),
      'B' => const StatusBadge(label: 'Class B (Pharmacy)', fg: AppColors.info, bg: AppColors.infoLight),
      'C' => const StatusBadge(label: 'Class C (Blocked)', fg: AppColors.error, bg: AppColors.errorLight),
      'D' => const StatusBadge(label: 'Class D (Special Risk)', fg: AppColors.warning, bg: AppColors.warningLight),
      _ => StatusBadge(label: 'Class $c'),
    };
  }

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: bg ?? AppColors.surfaceMuted,
        borderRadius: BorderRadius.circular(100),
      ),
      child: Text(
        label,
        style: TextStyle(
          fontSize: 11,
          fontWeight: FontWeight.w700,
          color: fg ?? AppColors.textPrimary,
        ),
      ),
    );
  }
}
