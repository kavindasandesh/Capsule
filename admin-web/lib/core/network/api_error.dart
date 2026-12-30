import 'package:dio/dio.dart';

/// Standardized error parsed from Spring Boot `ErrorResponse`.
class ApiError implements Exception {
  final String message;
  final int? statusCode;
  final String? code;
  final Map<String, String> fieldErrors;

  ApiError({
    required this.message,
    this.statusCode,
    this.code,
    this.fieldErrors = const {},
  });

  factory ApiError.fromDioException(DioException err) {
    switch (err.type) {
      case DioExceptionType.connectionTimeout:
      case DioExceptionType.sendTimeout:
      case DioExceptionType.receiveTimeout:
        return ApiError(
          message: 'Request timed out. Verify the CAPSULE backend is running.',
          statusCode: err.response?.statusCode,
        );
      case DioExceptionType.connectionError:
        return ApiError(
          message:
              'Cannot connect to the CAPSULE backend. Check that Spring Boot is running on port 8080 and CORS allows this origin.',
        );
      case DioExceptionType.badResponse:
        final status = err.response?.statusCode;
        final data = err.response?.data;
        String message = 'Server error ($status)';
        String? code;
        final Map<String, String> fieldErrors = {};

        if (data is Map) {
          code = data['error']?.toString() ?? data['code']?.toString();
          final rawFields = data['validationErrors'] ?? data['fieldErrors'];
          if (rawFields is Map) {
            rawFields.forEach((k, v) {
              if (k != null && v != null) {
                fieldErrors[k.toString()] = v.toString();
              }
            });
          }
          if (data['message'] != null && data['message'].toString().isNotEmpty) {
            message = data['message'].toString();
          }
          if (fieldErrors.isNotEmpty &&
              (message == 'Validation failed for input data' ||
                  message.startsWith('Server error'))) {
            message = fieldErrors.entries
                .map((e) => '${e.key}: ${e.value}')
                .join('\n');
          }
        } else if (data is String && data.isNotEmpty) {
          message = data;
        }
        return ApiError(
          message: message,
          statusCode: status,
          code: code,
          fieldErrors: fieldErrors,
        );
      case DioExceptionType.cancel:
        return ApiError(message: 'Request cancelled.');
      default:
        return ApiError(
          message: err.message ?? 'Unexpected network error.',
          statusCode: err.response?.statusCode,
        );
    }
  }

  @override
  String toString() => message;
}
