import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../models/admin_user_model.dart';
import '../models/paged_result.dart';

/// Admin user verification, filtering, file lookup, and block/unblock endpoints.
class ApiAdminUsersRepository {
  final Dio _dio;

  ApiAdminUsersRepository({Dio? dio}) : _dio = dio ?? DioClient.instance.dio;

  Future<PagedResult<AdminUserModel>> listUsers({
    bool pendingOnly = false,
    String? status,
    String? role,
    int page = 0,
    int size = 20,
  }) async {
    try {
      final path = pendingOnly ? '/admin/users/pending' : '/admin/users';
      final res = await _dio.get<dynamic>(
        path,
        queryParameters: {
          if (!pendingOnly && status != null && status.isNotEmpty) 'status': status,
          if (!pendingOnly && role != null && role.isNotEmpty) 'role': role,
          'page': page,
          'size': size,
        },
      );
      return PagedResult.fromJson(res.data, AdminUserModel.fromJson);
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminUserModel> getUser(String id) async {
    try {
      final res = await _dio.get<dynamic>('/admin/users/$id');
      return AdminUserModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<List<StoredFileModel>> getUserFiles(String id) async {
    try {
      final res = await _dio.get<dynamic>('/admin/users/$id/files');
      return DioClient.extractList(res.data)
          .whereType<Map<String, dynamic>>()
          .map(StoredFileModel.fromJson)
          .toList();
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminUserModel> approveUser(String id) async {
    try {
      final res = await _dio.post<dynamic>('/admin/users/$id/approve');
      return AdminUserModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminUserModel> rejectUser(String id, String reason) async {
    try {
      final res = await _dio.post<dynamic>(
        '/admin/users/$id/reject',
        data: {'reason': reason.trim()},
      );
      return AdminUserModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminUserModel> blockUser(String id, String reason) async {
    try {
      final res = await _dio.post<dynamic>(
        '/admin/users/$id/block',
        data: {'reason': reason.trim()},
      );
      return AdminUserModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminUserModel> unblockUser(String id) async {
    try {
      final res = await _dio.post<dynamic>('/admin/users/$id/unblock');
      return AdminUserModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<List<AdminUserModel>> listApprovedDoctors() async {
    final page = await listUsers(role: 'DOCTOR', status: 'APPROVED', size: 100);
    return page.content;
  }
}
