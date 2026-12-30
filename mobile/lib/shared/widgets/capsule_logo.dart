import 'dart:math' as math;
import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';

/// Vector illustration of the CAPSULE brand logo (half red, half white pill).
class CapsuleLogo extends StatelessWidget {
  final double size;
  final bool showShadow;

  const CapsuleLogo({
    super.key,
    this.size = 110,
    this.showShadow = true,
  });

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: size,
      height: size,
      child: CustomPaint(
        painter: _CapsuleLogoPainter(showShadow: showShadow),
      ),
    );
  }
}

class _CapsuleLogoPainter extends CustomPainter {
  final bool showShadow;

  _CapsuleLogoPainter({required this.showShadow});

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final pillWidth = size.width * 0.42;
    final pillHeight = size.height * 0.85;
    final radius = Radius.circular(pillWidth / 2);

    canvas.save();
    canvas.translate(center.dx, center.dy);
    // Rotate by 45 degrees like in the prototype
    canvas.rotate(math.pi / 4);

    if (showShadow) {
      final shadowPaint = Paint()
        ..color = Colors.black.withValues(alpha: 0.18)
        ..maskFilter = const MaskFilter.blur(BlurStyle.normal, 14);
      final shadowRect = RRect.fromRectAndRadius(
        Rect.fromCenter(
          center: const Offset(4, 8),
          width: pillWidth,
          height: pillHeight,
        ),
        radius,
      );
      canvas.drawRRect(shadowRect, shadowPaint);
    }

    // Top half (Red)
    final topPaint = Paint()..color = AppColors.capsuleRed;
    final topRect = Rect.fromLTWH(
      -pillWidth / 2,
      -pillHeight / 2,
      pillWidth,
      pillHeight / 2,
    );
    final topRRect = RRect.fromRectAndCorners(
      topRect,
      topLeft: radius,
      topRight: radius,
    );
    canvas.drawRRect(topRRect, topPaint);

    // Bottom half (White)
    final bottomPaint = Paint()..color = AppColors.capsuleWhite;
    final bottomRect = Rect.fromLTWH(
      -pillWidth / 2,
      0,
      pillWidth,
      pillHeight / 2,
    );
    final bottomRRect = RRect.fromRectAndCorners(
      bottomRect,
      bottomLeft: radius,
      bottomRight: radius,
    );
    canvas.drawRRect(bottomRRect, bottomPaint);

    // Center dividing line
    final linePaint = Paint()
      ..color = Colors.black.withValues(alpha: 0.08)
      ..strokeWidth = 1.5;
    canvas.drawLine(
      Offset(-pillWidth / 2, 0),
      Offset(pillWidth / 2, 0),
      linePaint,
    );

    canvas.restore();
  }

  @override
  bool shouldRepaint(covariant _CapsuleLogoPainter oldDelegate) =>
      oldDelegate.showShadow != showShadow;
}
