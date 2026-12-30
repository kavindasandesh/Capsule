import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';
import '../../data/models/claim_request_model.dart';
import '../../data/models/medicine_listing_model.dart';
import '../../data/models/prescription_model.dart';
import '../../data/models/user_model.dart';

/// Standard tones for status badges across the app.
enum StatusTone {
  success,
  warning,
  info,
  danger,
  neutral,
}

/// Reusable status chip featuring a leading dot (•) and prototype badge styling.
class StatusChip extends StatelessWidget {
  final String label;
  final StatusTone tone;
  final Color? backgroundColor;
  final Color? textColor;
  final Color? dotColor;
  final bool showDot;

  const StatusChip({
    super.key,
    required this.label,
    this.tone = StatusTone.neutral,
    this.backgroundColor,
    this.textColor,
    this.dotColor,
    this.showDot = true,
  });

  /// Factory helper for UserStatus
  factory StatusChip.userStatus(UserStatus status, {Key? key, bool showDot = true}) {
    final StatusTone tone;
    switch (status) {
      case UserStatus.approved:
        tone = StatusTone.success;
      case UserStatus.pending:
      case UserStatus.pendingReview:
        tone = StatusTone.warning;
      case UserStatus.rejected:
      case UserStatus.blocked:
        tone = StatusTone.danger;
    }
    return StatusChip(
      key: key,
      label: status.label,
      tone: tone,
      showDot: showDot,
    );
  }

  /// Factory helper for PrescriptionStatus
  factory StatusChip.prescriptionStatus(PrescriptionStatus status, {Key? key, bool showDot = true}) {
    final StatusTone tone;
    switch (status) {
      case PrescriptionStatus.approved:
        tone = StatusTone.success;
      case PrescriptionStatus.submitted:
      case PrescriptionStatus.autoChecked:
      case PrescriptionStatus.underReview:
      case PrescriptionStatus.doctorReview:
        tone = StatusTone.warning;
      case PrescriptionStatus.rejected:
      case PrescriptionStatus.expired:
        tone = StatusTone.danger;
    }
    return StatusChip(
      key: key,
      label: status.label,
      tone: tone,
      showDot: showDot,
    );
  }

  /// Factory helper for ListingStatus
  factory StatusChip.listingStatus(ListingStatus status, {Key? key, bool showDot = true}) {
    final StatusTone tone;
    switch (status) {
      case ListingStatus.listed:
        tone = StatusTone.success;
      case ListingStatus.submitted:
      case ListingStatus.autoChecked:
      case ListingStatus.underReview:
      case ListingStatus.reserved:
        tone = StatusTone.warning;
      case ListingStatus.rejected:
      case ListingStatus.expired:
      case ListingStatus.withdrawn:
        tone = StatusTone.danger;
      case ListingStatus.handedOver:
        tone = StatusTone.info;
    }
    return StatusChip(
      key: key,
      label: status.label,
      tone: tone,
      showDot: showDot,
    );
  }

  /// Factory helper for ClaimStatus
  factory StatusChip.claimStatus(ClaimStatus status, {Key? key, bool showDot = true}) {
    final StatusTone tone;
    switch (status) {
      case ClaimStatus.approved:
      case ClaimStatus.handedOver:
      case ClaimStatus.completed:
        tone = StatusTone.success;
      case ClaimStatus.requested:
      case ClaimStatus.adminReview:
        tone = StatusTone.warning;
      case ClaimStatus.rejected:
      case ClaimStatus.cancelled:
      case ClaimStatus.expired:
        tone = StatusTone.danger;
    }
    return StatusChip(
      key: key,
      label: status.label,
      tone: tone,
      showDot: showDot,
    );
  }

  @override
  Widget build(BuildContext context) {
    Color bg;
    Color fg;
    Color dot;

    switch (tone) {
      case StatusTone.success:
        bg = AppColors.successLight;
        fg = AppColors.success;
        dot = AppColors.success;
      case StatusTone.warning:
        bg = AppColors.warningLight;
        fg = const Color(0xFFC77700);
        dot = const Color(0xFFC77700);
      case StatusTone.info:
        bg = AppColors.surfaceSecondaryLight;
        fg = AppColors.primary;
        dot = AppColors.primary;
      case StatusTone.danger:
        bg = AppColors.errorLight;
        fg = AppColors.capsuleRed;
        dot = AppColors.capsuleRed;
      case StatusTone.neutral:
        bg = AppColors.surfaceSecondaryLight;
        fg = AppColors.textSecondaryLight;
        dot = AppColors.textSecondaryLight;
    }

    final effectiveBg = backgroundColor ?? bg;
    final effectiveFg = textColor ?? fg;
    final effectiveDot = dotColor ?? dot;

    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      decoration: BoxDecoration(
        color: effectiveBg,
        borderRadius: BorderRadius.circular(100),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (showDot) ...[
            Container(
              width: 6,
              height: 6,
              decoration: BoxDecoration(
                color: effectiveDot,
                shape: BoxShape.circle,
              ),
            ),
            const SizedBox(width: 5),
          ],
          Text(
            label,
            style: TextStyle(
              fontFamily: 'PlusJakartaSans',
              fontSize: 12,
              fontWeight: FontWeight.w600,
              color: effectiveFg,
            ),
          ),
        ],
      ),
    );
  }
}
