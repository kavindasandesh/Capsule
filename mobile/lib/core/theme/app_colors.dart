import 'package:flutter/material.dart';

/// Design tokens and color palette for the CAPSULE application.
/// Modern Medical Blue + Teal branding.
class AppColors {
  AppColors._();

  // ==========================================
  // PRIMARY BRAND COLORS - TEAL
  // ==========================================

  static const Color primary = Color(0xFF078F83);
  static const Color primaryLight = Color(0xFF26B5A5);
  static const Color primaryDark = Color(0xFF00695C);

  // ==========================================
  // SECONDARY BRAND COLORS - MEDICAL BLUE
  // ==========================================

  static const Color secondary = Color(0xFF1565C0);
  static const Color secondaryLight = Color(0xFF64A5F5);

  // ==========================================
  // CAPSULE LOGO COLORS
  // ==========================================

  static const Color capsuleRed = Color(0xFFEF4434);
  static const Color capsuleWhite = Color(0xFFFFFFFF);

  // ==========================================
  // BACKGROUND AND SURFACES - LIGHT MODE
  // ==========================================

  static const Color backgroundLight = Color(0xFFF4F8FA);
  static const Color surfaceLight = Color(0xFFFFFFFF);
  static const Color surfaceSecondaryLight = Color(0xFFEAF3F3);

  // ==========================================
  // STATUS COLORS
  // ==========================================

  // Success / Verified / Available
  static const Color success = Color(0xFF16834A);
  static const Color successLight = Color(0xFFE8F5EC);

  // Warning / Low stock / Expiring soon
  static const Color warning = Color(0xFFF9A825);
  static const Color warningLight = Color(0xFFFFF4DE);

  // Error / Expired / Out of stock
  static const Color error = Color(0xFFD93636);
  static const Color errorLight = Color(0xFFFFF0EE);

  // Information / Pending verification
  static const Color info = Color(0xFF1565C0);
  static const Color infoLight = Color(0xFFE8F1FC);

  // ==========================================
  // TEXT COLORS - LIGHT MODE
  // ==========================================

  static const Color textPrimaryLight = Color(0xFF263238);
  static const Color textSecondaryLight = Color(0xFF60777E);
  static const Color textDisabledLight = Color(0xFF9EADB2);

  // ==========================================
  // BORDERS AND DIVIDERS
  // ==========================================

  static const Color borderLight = Color(0xFFDFE8EA);

  // ==========================================
  // GRADIENTS
  // ==========================================

  static const LinearGradient primaryGradient = LinearGradient(
    colors: [
      Color(0xFF0BAE9B),
      Color(0xFF00695C),
    ],
    begin: Alignment.topLeft,
    end: Alignment.bottomRight,
  );
}
