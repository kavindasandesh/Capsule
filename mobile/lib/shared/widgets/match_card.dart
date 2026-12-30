import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';
import 'status_chip.dart';

/// Match Card matching the exact layout of the CAPSULE design system prototype.
class MatchCard extends StatelessWidget {
  final String medicineName;
  final String subtitle;
  final String quantityText;
  final String distanceText;
  final String expiryText;
  final String? statusLabel;
  final StatusTone? statusTone;
  final String? tagLabel;
  final VoidCallback? onTap;

  const MatchCard({
    super.key,
    required this.medicineName,
    required this.subtitle,
    required this.quantityText,
    required this.distanceText,
    required this.expiryText,
    this.statusLabel,
    this.statusTone,
    this.tagLabel,
    this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: AppColors.borderLight),
      ),
      child: Material(
        color: Colors.transparent,
        child: InkWell(
          borderRadius: BorderRadius.circular(16),
          onTap: onTap,
          child: Padding(
            padding: const EdgeInsets.all(16.0),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                // Top row: Pill icon + Title + Subtitle
                Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Container(
                      width: 44,
                      height: 44,
                      decoration: BoxDecoration(
                        color: AppColors.surfaceSecondaryLight,
                        borderRadius: BorderRadius.circular(12),
                      ),
                      child: const Center(
                        child: Icon(
                          Icons.medication_outlined,
                          color: AppColors.primary,
                          size: 24,
                        ),
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            medicineName,
                            style: const TextStyle(
                              fontFamily: 'PlusJakartaSans',
                              fontSize: 16,
                              fontWeight: FontWeight.w700,
                              color: AppColors.textPrimaryLight,
                            ),
                          ),
                          const SizedBox(height: 3),
                          Text(
                            subtitle,
                            style: const TextStyle(
                              fontFamily: 'PlusJakartaSans',
                              fontSize: 13,
                              color: AppColors.textSecondaryLight,
                            ),
                          ),
                        ],
                      ),
                    ),
                    if (statusLabel != null && tagLabel == null)
                      StatusChip(label: statusLabel!, tone: statusTone ?? StatusTone.neutral),
                  ],
                ),
                const SizedBox(height: 14),

                // Middle row: Quantity, Distance, Expiry
                Row(
                  children: [
                    _IconText(
                      icon: Icons.medication_liquid_outlined,
                      text: quantityText,
                    ),
                    const SizedBox(width: 14),
                    _IconText(
                      icon: Icons.location_on_outlined,
                      text: distanceText,
                    ),
                    const SizedBox(width: 14),
                    _IconText(
                      icon: Icons.calendar_today_outlined,
                      text: expiryText,
                    ),
                  ],
                ),

                // Bottom row: Status chip / Offer tag / Chevron
                if (statusLabel != null || tagLabel != null) ...[
                  const SizedBox(height: 12),
                  Row(
                    children: [
                      if (statusLabel != null) StatusChip(label: statusLabel!, tone: statusTone ?? StatusTone.neutral),
                      if (statusLabel != null && tagLabel != null)
                        const SizedBox(width: 8),
                      if (tagLabel != null)
                        Text(
                          tagLabel!,
                          style: TextStyle(
                            fontFamily: 'PlusJakartaSans',
                            fontSize: 12,
                            fontWeight: FontWeight.w600,
                            color: tagLabel!.toLowerCase().contains('free')
                                ? AppColors.success
                                : AppColors.textSecondaryLight,
                          ),
                        ),
                      const Spacer(),
                      const Icon(
                        Icons.chevron_right,
                        size: 20,
                        color: AppColors.textSecondaryLight,
                      ),
                    ],
                  ),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _IconText extends StatelessWidget {
  final IconData icon;
  final String text;

  const _IconText({required this.icon, required this.text});

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Icon(icon, size: 14, color: AppColors.textSecondaryLight),
        const SizedBox(width: 4),
        Text(
          text,
          style: const TextStyle(
            fontFamily: 'PlusJakartaSans',
            fontSize: 12,
            color: AppColors.textSecondaryLight,
          ),
        ),
      ],
    );
  }
}
