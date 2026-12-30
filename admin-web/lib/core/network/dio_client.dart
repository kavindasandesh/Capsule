import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import '../config/env.dart';
import 'auth_interceptor.dart';

/// Singleton Dio client and formatting helpers for the CAPSULE Admin API.
class DioClient {
  DioClient._();
  static final DioClient instance = DioClient._();

  final AuthInterceptor authInterceptor = AuthInterceptor();

  late final Dio dio = Dio(
    BaseOptions(
      baseUrl: Env.baseUrl,
      connectTimeout: Env.connectTimeout,
      receiveTimeout: Env.receiveTimeout,
      responseType: ResponseType.json,
    ),
  )..interceptors.addAll([
      authInterceptor,
      if (kDebugMode)
        LogInterceptor(
          request: true,
          requestHeader: false,
          requestBody: false,
          responseHeader: false,
          responseBody: false,
          error: true,
        ),
    ]);

  static Map<String, dynamic> extractMap(dynamic data) {
    if (data is Map<String, dynamic>) return data;
    return const {};
  }

  static List<dynamic> extractList(dynamic data) {
    if (data is List) return data;
    if (data is Map && data['content'] is List) {
      return data['content'] as List<dynamic>;
    }
    return const [];
  }

  static String formatStrength({
    dynamic strengthValue,
    dynamic strengthUnit,
    dynamic strengthLabel,
  }) {
    if (strengthLabel != null && strengthLabel.toString().trim().isNotEmpty) {
      return strengthLabel.toString().trim();
    }
    if (strengthValue == null) return '-';
    final n = num.tryParse(strengthValue.toString());
    final numStr = n == null
        ? strengthValue.toString()
        : (n == n.roundToDouble()
            ? n.toInt().toString()
            : n.toString().replaceAll(RegExp(r'0+$'), '').replaceAll(RegExp(r'\.$'), ''));
    final unit = (strengthUnit?.toString() ?? '').toUpperCase();
    final unitLabel = switch (unit) {
      'MG' => 'mg',
      'ML' => 'ml',
      'MG_PER_ML' => 'mg/ml',
      'IU' => 'IU',
      'IU_PER_ML' => 'IU/ml',
      'UNITS' => 'units',
      'UNITS_PER_ML' => 'units/ml',
      _ => unit.toLowerCase(),
    };
    return '$numStr $unitLabel'.trim();
  }

  static String formatDosageForm(String raw) {
    return switch (raw.toUpperCase()) {
      'TABLET' => 'Tablet',
      'CAPSULE' => 'Capsule',
      'ORAL_SOLUTION' => 'Oral Solution',
      'ORAL_GRANULES' => 'Oral Granules',
      'SC_INJECTION' => 'SC Injection',
      'SC_PEN' => 'SC Pen',
      'IV_INFUSION' => 'IV Infusion',
      'IV_INJECTION' => 'IV Injection',
      'IM_INJECTION' => 'IM Injection',
      'INHALATION' => 'Inhalation',
      'IMPLANT' => 'Implant',
      _ => raw,
    };
  }

  static String formatDate(DateTime? dt) {
    if (dt == null) return '-';
    final y = dt.year.toString().padLeft(4, '0');
    final m = dt.month.toString().padLeft(2, '0');
    final d = dt.day.toString().padLeft(2, '0');
    return '$y-$m-$d';
  }

  static String formatDateTime(DateTime? dt) {
    if (dt == null) return '-';
    final local = dt.toLocal();
    final h = local.hour.toString().padLeft(2, '0');
    final min = local.minute.toString().padLeft(2, '0');
    return '${formatDate(local)} $h:$min';
  }

  static const List<String> allDosageForms = [
    'TABLET',
    'CAPSULE',
    'ORAL_SOLUTION',
    'ORAL_GRANULES',
    'SC_INJECTION',
    'SC_PEN',
    'IV_INFUSION',
    'IV_INJECTION',
    'IM_INJECTION',
    'INHALATION',
    'IMPLANT',
  ];
}
