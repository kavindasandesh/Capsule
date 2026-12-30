import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../models/admin_claim_model.dart';
import '../models/paged_result.dart';

/// Admin claim oversight, handover arrangement, issue resolution & doctor confirmation.
class ApiAdminClaimsRepository {
  final Dio _dio;

  ApiAdminClaimsRepository({Dio? dio}) : _dio = dio ?? DioClient.instance.dio;

  Future<PagedResult<AdminClaimModel>> listClaims({
    bool pendingOnly = false,
    String? status,
    bool? urgent,
    int page = 0,
    int size = 20,
  }) async {
    try {
      final path = pendingOnly ? '/admin/claims/pending' : '/admin/claims';
      final res = await _dio.get<dynamic>(
        path,
        queryParameters: {
          if (!pendingOnly && status != null && status.isNotEmpty) 'status': status,
          if (!pendingOnly && urgent != null) 'urgent': urgent,
          'page': page,
          'size': size,
        },
      );
      return PagedResult.fromJson(res.data, AdminClaimModel.fromJson);
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminClaimModel> getClaim(String id) async {
    try {
      final res = await _dio.get<dynamic>('/admin/claims/$id');
      return AdminClaimModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminClaimModel> approve(String id, {String? reason}) async {
    try {
      final res = await _dio.post<dynamic>(
        '/admin/claims/$id/approve',
        data: (reason != null && reason.trim().isNotEmpty)
            ? {'reason': reason.trim()}
            : null,
      );
      return AdminClaimModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminClaimModel> reject(String id, String reason) async {
    try {
      final res = await _dio.post<dynamic>(
        '/admin/claims/$id/reject',
        data: {'reason': reason.trim()},
      );
      return AdminClaimModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminClaimModel> arrangeHandover(String id, String handoverNote) async {
    try {
      final res = await _dio.post<dynamic>(
        '/admin/claims/$id/arrange-handover',
        data: {'handoverNote': handoverNote.trim()},
      );
      return AdminClaimModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminClaimModel> resolveIssue({
    required String id,
    required String action, // CANCEL or RESUME
    required String reason,
  }) async {
    try {
      final res = await _dio.post<dynamic>(
        '/admin/claims/$id/resolve-issue',
        data: {'action': action, 'reason': reason.trim()},
      );
      return AdminClaimModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<void> requestDoctorConfirmation({
    required String claimId,
    required String doctorId,
    String? note,
  }) async {
    try {
      await _dio.post<dynamic>(
        '/admin/claims/$claimId/request-doctor-confirmation',
        data: {
          'doctorId': doctorId,
          if (note != null && note.trim().isNotEmpty) 'note': note.trim(),
        },
      );
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }
}
