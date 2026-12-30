import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../models/admin_report_model.dart';
import '../models/paged_result.dart';

/// Admin user misuse report triage & resolution (`/api/v1/admin/user-reports`).
class ApiAdminReportsRepository {
  final Dio _dio;

  ApiAdminReportsRepository({Dio? dio}) : _dio = dio ?? DioClient.instance.dio;

  Future<PagedResult<AdminReportModel>> listReports({
    String? status,
    String? type,
    int page = 0,
    int size = 20,
  }) async {
    try {
      final res = await _dio.get<dynamic>(
        '/admin/user-reports',
        queryParameters: {
          if (status != null && status.isNotEmpty) 'status': status,
          if (type != null && type.isNotEmpty) 'type': type,
          'page': page,
          'size': size,
        },
      );
      return PagedResult.fromJson(res.data, AdminReportModel.fromJson);
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminReportModel> startReview(String id) async {
    try {
      final res = await _dio.post<dynamic>('/admin/user-reports/$id/start-review');
      return AdminReportModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminReportModel> resolve({
    required String id,
    required String action, // DISMISS, RESOLVE_NO_ACTION, BLOCK_USER, REJECT_LISTING
    required String note,
  }) async {
    try {
      final res = await _dio.post<dynamic>(
        '/admin/user-reports/$id/resolve',
        data: {'action': action, 'note': note.trim()},
      );
      return AdminReportModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }
}
