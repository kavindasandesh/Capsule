import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import '../config/env.dart';
import 'auth_interceptor.dart';

/// Singleton Dio network client configured with interceptors, base options,
/// and shared CAPSULE backend contract helpers (2-step file uploads, paging,
/// dosage form / quantity unit / strength normalization).
class DioClient {
  DioClient._();
  static final DioClient instance = DioClient._();

  late final AuthInterceptor _authInterceptor = AuthInterceptor();

  /// Registers a callback invoked when JWT refresh fails and local tokens are cleared.
  void setOnSessionExpired(void Function()? callback) {
    _authInterceptor.onSessionExpired = callback;
  }

  late final Dio dio = Dio(
    BaseOptions(
      baseUrl: Env.baseUrl,
      connectTimeout: Env.connectTimeout,
      receiveTimeout: Env.receiveTimeout,
      responseType: ResponseType.json,
    ),
  )..interceptors.addAll([
      _authInterceptor,
      if (kDebugMode)
        LogInterceptor(
          request: true,
          requestHeader: false, // Never log auth headers or tokens
          requestBody: false, // Never log request body with passwords
          responseHeader: false,
          responseBody: true,
          error: true,
        ),
    ]);

  /// True when [path] points to a local file on the device (not a URL or backend UUID).
  static bool isLocalFile(String path) {
    if (path.isEmpty) return false;
    if (path.startsWith('http://') || path.startsWith('https://')) return false;
    if (isUuid(path)) return false;
    return true;
  }

  /// True when [value] looks like a UUID (e.g. a backend StoredFile ID).
  static bool isUuid(String value) {
    return RegExp(
      r'^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$',
    ).hasMatch(value.trim());
  }

  /// Safely extracts a list from bare JSON arrays, Spring Page/PageResponse (`content`),
  /// or `{ "data": [...] }` / `{ "items": [...] }` envelopes.
  static List<dynamic> extractList(dynamic responseData) {
    if (responseData is List) return responseData;
    if (responseData is Map) {
      if (responseData['content'] is List) {
        return responseData['content'] as List<dynamic>;
      }
      if (responseData['data'] is List) {
        return responseData['data'] as List<dynamic>;
      }
      if (responseData['items'] is List) {
        return responseData['items'] as List<dynamic>;
      }
    }
    return const [];
  }

  /// Safely extracts an object map from flat JSON or `{ "data": {...} }`.
  static Map<String, dynamic> extractMap(dynamic responseData) {
    if (responseData is Map<String, dynamic>) {
      if (responseData['data'] is Map<String, dynamic>) {
        return responseData['data'] as Map<String, dynamic>;
      }
      return responseData;
    }
    return const {};
  }

  /// Builds a multipart image part (JPEG/PNG/PDF) from a local file path.
  static Future<MultipartFile> imagePart(String path) {
    final fileName = path.split(RegExp(r'[\\/]')).last;
    final lower = fileName.toLowerCase();
    final DioMediaType mediaType;
    if (lower.endsWith('.png')) {
      mediaType = DioMediaType('image', 'png');
    } else if (lower.endsWith('.pdf')) {
      mediaType = DioMediaType('application', 'pdf');
    } else {
      mediaType = DioMediaType('image', 'jpeg');
    }
    return MultipartFile.fromFile(
      path,
      filename: fileName,
      contentType: mediaType,
    );
  }

  /// Builds a JSON part, matching a Spring Boot `@RequestPart("data")` parameter.
  static MultipartFile jsonPart(Map<String, dynamic> json) {
    return MultipartFile.fromString(
      jsonEncode(json),
      contentType: DioMediaType('application', 'json'),
    );
  }

  /// Converts every local path in [paths] into multipart image parts.
  static Future<List<MultipartFile>> imageParts(List<String> paths) {
    return Future.wait(paths.where(isLocalFile).map(imagePart));
  }

  /// Uploads a single file to `POST /api/v1/files` and returns the backend file UUID.
  static Future<String> uploadFile(
    Dio dio, {
    required String localPath,
    required String purpose,
  }) async {
    final formData = FormData.fromMap({
      'file': await imagePart(localPath),
      'purpose': purpose,
    });
    final response = await dio.post<dynamic>('/files', data: formData);
    final data = extractMap(response.data);
    final id = data['id']?.toString();
    if (id == null || id.isEmpty) {
      throw StateError('File upload did not return a file ID');
    }
    return id;
  }

  /// Uploads all local files in [paths] (keeping already-uploaded UUIDs as-is).
  static Future<List<String>> uploadFiles(
    Dio dio, {
    required List<String> paths,
    required String purpose,
  }) async {
    final fileIds = <String>[];
    for (final path in paths) {
      if (isUuid(path)) {
        fileIds.add(path);
      } else if (isLocalFile(path)) {
        fileIds.add(await uploadFile(dio, localPath: path, purpose: purpose));
      }
    }
    return fileIds;
  }

  /// Formats a [DateTime] as `YYYY-MM-DD` for Spring Boot `LocalDate` fields.
  static String formatDateOnly(DateTime dt) {
    final y = dt.year.toString().padLeft(4, '0');
    final m = dt.month.toString().padLeft(2, '0');
    final d = dt.day.toString().padLeft(2, '0');
    return '$y-$m-$d';
  }

  /// Maps UI dosage form labels to backend `DosageForm` enum names.
  static String mapDosageFormToApi(String form) {
    final normalized = form.trim().toUpperCase().replaceAll(RegExp(r'[\s\-]+'), '_');
    switch (normalized) {
      case 'TABLET':
      case 'TABLETS':
        return 'TABLET';
      case 'CAPSULE':
      case 'CAPSULES':
        return 'CAPSULE';
      case 'ORAL_SOLUTION':
      case 'SYRUP':
      case 'LIQUID':
        return 'ORAL_SOLUTION';
      case 'ORAL_GRANULES':
      case 'GRANULES':
      case 'SACHET':
        return 'ORAL_GRANULES';
      case 'SC_INJECTION':
      case 'INJECTION':
        return 'SC_INJECTION';
      case 'SC_PEN':
      case 'PEN':
        return 'SC_PEN';
      case 'IV_INFUSION':
      case 'INFUSION':
        return 'IV_INFUSION';
      case 'IV_INJECTION':
        return 'IV_INJECTION';
      case 'IM_INJECTION':
        return 'IM_INJECTION';
      case 'INHALATION':
      case 'INHALER':
        return 'INHALATION';
      case 'IMPLANT':
        return 'IMPLANT';
      default:
        return normalized;
    }
  }

  /// Formats a backend `DosageForm` enum into a user-friendly label.
  static String formatDosageForm(String apiForm) {
    switch (apiForm.trim().toUpperCase()) {
      case 'TABLET':
        return 'Tablet';
      case 'CAPSULE':
        return 'Capsule';
      case 'ORAL_SOLUTION':
        return 'Oral Solution';
      case 'ORAL_GRANULES':
        return 'Oral Granules';
      case 'SC_INJECTION':
        return 'SC Injection';
      case 'SC_PEN':
        return 'SC Pen';
      case 'IV_INFUSION':
        return 'IV Infusion';
      case 'IV_INJECTION':
        return 'IV Injection';
      case 'IM_INJECTION':
        return 'IM Injection';
      case 'INHALATION':
        return 'Inhalation';
      case 'IMPLANT':
        return 'Implant';
      default:
        return apiForm;
    }
  }

  /// Returns a backend-compatible `QuantityUnit` for the given API `DosageForm`.
  static String defaultQuantityUnitForDosageForm(String apiDosageForm) {
    switch (apiDosageForm.trim().toUpperCase()) {
      case 'TABLET':
        return 'TABLET';
      case 'CAPSULE':
        return 'CAPSULE';
      case 'ORAL_SOLUTION':
        return 'BOTTLE';
      case 'ORAL_GRANULES':
        return 'SACHET';
      case 'SC_PEN':
        return 'PEN';
      case 'SC_INJECTION':
      case 'IV_INJECTION':
      case 'IM_INJECTION':
      case 'IV_INFUSION':
      case 'INHALATION':
        return 'VIAL';
      case 'IMPLANT':
      default:
        return 'OTHER';
    }
  }

  /// Formats backend `QuantityUnit` enums for UI display.
  static String formatQuantityUnit(String apiUnit) {
    switch (apiUnit.trim().toUpperCase()) {
      case 'TABLET':
        return 'tablets';
      case 'CAPSULE':
        return 'capsules';
      case 'VIAL':
        return 'vials';
      case 'PEN':
        return 'pens';
      case 'BOTTLE':
        return 'bottles';
      case 'SACHET':
        return 'sachets';
      case 'AMPOULE':
        return 'ampoules';
      case 'OTHER':
        return 'units';
      default:
        return apiUnit.toLowerCase();
    }
  }

  /// Formats backend `strengthValue` + `strengthUnit` or `strengthLabel` into e.g. `"400 mg"`.
  static String formatBackendStrength({
    dynamic strengthValue,
    dynamic strengthUnit,
    dynamic strengthLabel,
  }) {
    if (strengthLabel != null && strengthLabel.toString().trim().isNotEmpty) {
      return strengthLabel.toString().trim();
    }
    if (strengthValue == null) return '';
    final numVal = num.tryParse(strengthValue.toString());
    final valueStr = numVal == null
        ? strengthValue.toString()
        : (numVal == numVal.roundToDouble()
            ? numVal.toInt().toString()
            : numVal.toString().replaceAll(RegExp(r'0+$'), '').replaceAll(RegExp(r'\.$'), ''));
    final rawUnit = strengthUnit?.toString().trim().toUpperCase() ?? '';
    final unitStr = switch (rawUnit) {
      'MG' => 'mg',
      'ML' => 'ml',
      'MG_PER_ML' => 'mg/ml',
      'IU' => 'IU',
      'IU_PER_ML' => 'IU/ml',
      'UNITS' => 'units',
      'UNITS_PER_ML' => 'units/ml',
      _ => rawUnit.toLowerCase(),
    };
    return '$valueStr $unitStr'.trim();
  }

  /// Parses a UI strength string (e.g. `"400 mg"` or `"24mg/26mg"`) into
  /// backend DTO fields (`strengthValue` + `strengthUnit` OR `strengthLabel`).
  static Map<String, dynamic> buildStrengthPayload(
    String rawStrength, {
    bool isCombination = false,
  }) {
    final trimmed = rawStrength.trim();
    if (isCombination ||
        RegExp(r'\d+\s*[a-zA-Z]+\s*/\s*\d+\s*[a-zA-Z]+').hasMatch(trimmed)) {
      return {
        'strengthLabel': trimmed.toLowerCase().replaceAll(RegExp(r'\s+'), ''),
      };
    }

    final match = RegExp(r'^(\d+(?:\.\d+)?)\s*(.+)$').firstMatch(trimmed);
    if (match != null) {
      final value = double.tryParse(match.group(1)!);
      final rawUnit = match.group(2)!.trim().toLowerCase().replaceAll(' ', '');
      final apiUnit = switch (rawUnit) {
        'g' || 'gm' || 'grams' => 'g',
        'mg' => 'mg',
        'mcg' || 'ug' || 'µg' => 'mcg',
        'ml' => 'ml',
        'mg/ml' || 'mg_per_ml' => 'mg/ml',
        'mcg/ml' || 'mcg_per_ml' => 'mcg/ml',
        'iu' => 'IU',
        'iu/ml' || 'iu_per_ml' => 'IU/ml',
        'unit' || 'units' => 'units',
        'unit/ml' || 'units/ml' || 'units_per_ml' => 'units/ml',
        _ => rawUnit,
      };
      if (value != null) {
        return {
          'strengthValue': value,
          'strengthUnit': apiUnit,
        };
      }
    }

    return {
      'strengthLabel': trimmed.toLowerCase().replaceAll(RegExp(r'\s+'), ''),
    };
  }
}
