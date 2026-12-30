import 'package:dio/dio.dart';

/// Standardized API error representation across network calls.
class ApiError implements Exception {
  final String message;
  final int? statusCode;
  final String? code;
  final Map<String, String> fieldErrors;
  final dynamic details;

  ApiError({
    required this.message,
    this.statusCode,
    this.code,
    this.fieldErrors = const {},
    this.details,
  });

  factory ApiError.fromDioException(DioException dioException) {
    switch (dioException.type) {
      case DioExceptionType.connectionTimeout:
      case DioExceptionType.sendTimeout:
      case DioExceptionType.receiveTimeout:
        return ApiError(
          message: 'Connection timed out. Please check your internet connection.',
          statusCode: dioException.response?.statusCode,
        );
      case DioExceptionType.badResponse:
        final status = dioException.response?.statusCode;
        final data = dioException.response?.data;
        String message = 'Received invalid response from server ($status)';
        String? code;
        final Map<String, String> fieldErrors = {};

        if (data is Map) {
          code = data['code']?.toString() ?? data['error']?.toString();
          final rawFieldErrors = data['validationErrors'] ?? data['fieldErrors'];
          if (rawFieldErrors is Map) {
            rawFieldErrors.forEach((k, v) {
              if (k != null && v != null) {
                fieldErrors[k.toString()] = v.toString();
              }
            });
          }
          if (data['message'] != null && data['message'].toString().isNotEmpty) {
            message = data['message'].toString();
          }
          // Surface the specific validation error(s) when Spring returns the generic wrapper message
          if (fieldErrors.isNotEmpty &&
              (message == 'Validation failed for input data' || message.startsWith('Received invalid'))) {
            message = fieldErrors.values.join('\n');
          }
        } else if (data is String && data.isNotEmpty) {
          message = data;
        }

        return ApiError(
          message: message,
          statusCode: status,
          code: code,
          fieldErrors: fieldErrors,
          details: data,
        );
      case DioExceptionType.cancel:
        return ApiError(message: 'Request was cancelled.');
      case DioExceptionType.connectionError:
        return ApiError(
          message: 'Unable to reach the server. Please verify network access.',
        );
      default:
        return ApiError(
          message: dioException.message ?? 'An unexpected network error occurred.',
          statusCode: dioException.response?.statusCode,
        );
    }
  }

  @override
  String toString() => 'ApiError(code: $statusCode, message: $message)';
}
