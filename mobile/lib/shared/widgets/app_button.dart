import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';

enum AppButtonVariant {
  primary, // Solid Teal (#078F83)
  danger, // Solid Red (#EF4434)
  secondary, // Soft Mint (#EAF3F3) with dark teal text
  outline, // White background with border
  white, // Pure white pill with teal text (used on splash)
  outlineWhite, // Transparent pill with white border (used on splash)
}

/// Pill-shaped button matching the CAPSULE prototype specifications.
class AppButton extends StatelessWidget {
  final String text;
  final VoidCallback? onPressed;
  final bool isLoading;
  final IconData? icon;
  final AppButtonVariant variant;
  final bool isFullWidth;
  final double height;
  final TextStyle? textStyle;
  final Color? textColor;
  final Color? borderColor;

  const AppButton({
    super.key,
    required this.text,
    this.onPressed,
    this.isLoading = false,
    this.icon,
    this.variant = AppButtonVariant.primary,
    this.isFullWidth = true,
    this.height = 52.0,
    this.textStyle,
    this.textColor,
    this.borderColor,
  });

  @override
  Widget build(BuildContext context) {
    final effectiveOnPressed = isLoading ? null : onPressed;

    Color bg;
    Color fg;
    BorderSide border = BorderSide.none;

    switch (variant) {
      case AppButtonVariant.primary:
        bg = AppColors.primary;
        fg = Colors.white;
        break;
      case AppButtonVariant.danger:
        bg = AppColors.capsuleRed;
        fg = Colors.white;
        break;
      case AppButtonVariant.secondary:
        bg = AppColors.surfaceSecondaryLight;
        fg = AppColors.primary;
        break;
      case AppButtonVariant.outline:
        bg = Colors.white;
        fg = AppColors.primary;
        border = const BorderSide(color: AppColors.borderLight, width: 1.5);
        break;
      case AppButtonVariant.white:
        bg = Colors.white;
        fg = AppColors.primaryDark;
        break;
      case AppButtonVariant.outlineWhite:
        bg = Colors.transparent;
        fg = Colors.white;
        border = const BorderSide(color: Colors.white, width: 1.5);
        break;
    }

    final effectiveFg = textColor ?? fg;
    final effectiveBorder = borderColor != null
        ? BorderSide(color: borderColor!, width: 1.5)
        : border;

    Widget content = Row(
      mainAxisSize: MainAxisSize.min,
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        if (isLoading) ...[
          SizedBox(
            width: 20,
            height: 20,
            child: CircularProgressIndicator(
              strokeWidth: 2,
              valueColor: AlwaysStoppedAnimation<Color>(effectiveFg),
            ),
          ),
          const SizedBox(width: 10),
        ] else if (icon != null) ...[
          Icon(icon, size: 20, color: effectiveFg),
          const SizedBox(width: 8),
        ],
        Flexible(
          child: Text(
            text,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: textStyle ??
                TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontWeight: FontWeight.w700,
                  fontSize: 15,
                  color: effectiveFg,
                ),
          ),
        ),
      ],
    );

    return SizedBox(
      width: isFullWidth ? double.infinity : null,
      height: height,
      child: Material(
        color: bg,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(100), // Pill shape
          side: effectiveBorder,
        ),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: effectiveOnPressed,
          splashColor: effectiveFg.withValues(alpha: 0.12),
          highlightColor: effectiveFg.withValues(alpha: 0.06),
          child: Center(
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 24),
              child: content,
            ),
          ),
        ),
      ),
    );
  }
}
