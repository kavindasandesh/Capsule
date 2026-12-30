import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../models/dashboard_summary_models.dart';

/// Fetches the 4 summary report endpoints under `/api/v1/admin/reports/*-summary`.
class ApiAdminDashboardRepository {
  final Dio _dio;

  ApiAdminDashboardRepository({Dio? dio}) : _dio = dio ?? DioClient.instance.dio;

  Future<DashboardSummaryModel> loadSummary({
    String? dateFrom,
    String? dateTo,
  }) async {
    final params = <String, dynamic>{
      if (dateFrom != null) 'dateFrom': dateFrom,
      if (dateTo != null) 'dateTo': dateTo,
    };
    try {
      final responses = await Future.wait([
        _dio.get<dynamic>('/admin/reports/verifications-summary', queryParameters: params),
        _dio.get<dynamic>('/admin/reports/listings-summary', queryParameters: params),
        _dio.get<dynamic>('/admin/reports/handovers-summary', queryParameters: params),
        _dio.get<dynamic>('/admin/reports/user-reports-summary', queryParameters: params),
      ]);
      return DashboardSummaryModel.fromReports(
        verifications: DioClient.extractMap(responses[0].data),
        listings: DioClient.extractMap(responses[1].data),
        handovers: DioClient.extractMap(responses[2].data),
        userReports: DioClient.extractMap(responses[3].data),
      );
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }
}
