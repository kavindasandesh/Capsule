import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import 'report_repository.dart';

/// Remote REST implementation of [ReportRepository] backed by `POST /api/v1/reports`.
class ApiReportRepository implements ReportRepository {
  final Dio _dio;

  ApiReportRepository({Dio? dio}) : _dio = dio ?? DioClient.instance.dio;

  @override
  Future<void> submitListingReport({
    required String listingId,
    required String description,
  }) async {
    try {
      await _dio.post<dynamic>(
        '/reports',
        data: {
          'reportType': 'SUSPICIOUS_LISTING',
          'listingId': listingId,
          'description': description.trim(),
        },
      );
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<void> submitUserReport({
    required String claimId,
    required String description,
  }) async {
    try {
      await _dio.post<dynamic>(
        '/reports',
        data: {
          'reportType': 'SUSPICIOUS_USER',
          'claimId': claimId,
          'description': description.trim(),
        },
      );
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }
}
