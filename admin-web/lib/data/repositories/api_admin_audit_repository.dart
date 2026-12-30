import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../models/audit_log_model.dart';
import '../models/paged_result.dart';

/// Read-only append-only audit log query repository (`/api/v1/admin/audit-logs`).
class ApiAdminAuditRepository {
  final Dio _dio;

  ApiAdminAuditRepository({Dio? dio}) : _dio = dio ?? DioClient.instance.dio;

  Future<PagedResult<AuditLogModel>> listAuditLogs({
    String? action,
    String? entityType,
    String? entityId,
    int page = 0,
    int size = 25,
  }) async {
    try {
      final res = await _dio.get<dynamic>(
        '/admin/audit-logs',
        queryParameters: {
          if (action != null && action.trim().isNotEmpty) 'action': action.trim(),
          if (entityType != null && entityType.trim().isNotEmpty)
            'entityType': entityType.trim(),
          if (entityId != null && entityId.trim().isNotEmpty)
            'entityId': entityId.trim(),
          'page': page,
          'size': size,
        },
      );
      return PagedResult.fromJson(res.data, AuditLogModel.fromJson);
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }
}
