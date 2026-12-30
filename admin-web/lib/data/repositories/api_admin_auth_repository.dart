import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../../core/storage/web_token_storage.dart';
import '../models/admin_user_model.dart';

/// Admin authentication against `/api/v1/auth/login`, `/auth/logout`, and `/users/me`.
class ApiAdminAuthRepository {
  final Dio _dio;
  final WebTokenStorage _storage;

  ApiAdminAuthRepository({Dio? dio, WebTokenStorage? storage})
      : _dio = dio ?? DioClient.instance.dio,
        _storage = storage ?? WebTokenStorage.instance;

  Future<AdminUserModel> login({
    required String email,
    required String password,
  }) async {
    try {
      final res = await _dio.post<dynamic>(
        '/auth/login',
        data: {'email': email.trim(), 'password': password},
      );
      final data = DioClient.extractMap(res.data);
      final userMap = data['user'] is Map<String, dynamic>
          ? data['user'] as Map<String, dynamic>
          : data;
      final user = AdminUserModel.fromJson(userMap);

      if (!user.isAdmin) {
        await _storage.clearAll();
        throw ApiError(
          statusCode: 403,
          message:
              'Not an admin account. Only CAPSULE administrators may sign in here.',
        );
      }

      final accessToken = data['accessToken']?.toString();
      final refreshToken = data['refreshToken']?.toString();
      if (accessToken == null || accessToken.isEmpty) {
        throw ApiError(message: 'Login response did not contain an access token.');
      }

      await _storage.saveTokens(
        accessToken: accessToken,
        refreshToken: refreshToken,
      );
      return user;
    } on ApiError {
      rethrow;
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminUserModel?> restoreSession() async {
    if (!await _storage.hasAccessToken()) return null;
    try {
      final res = await _dio.get<dynamic>('/users/me');
      final user = AdminUserModel.fromJson(DioClient.extractMap(res.data));
      if (!user.isAdmin) {
        await _storage.clearAll();
        return null;
      }
      return user;
    } on DioException catch (e) {
      if (e.response?.statusCode == 401 || e.response?.statusCode == 403) {
        await _storage.clearAll();
        return null;
      }
      throw ApiError.fromDioException(e);
    }
  }

  Future<void> logout() async {
    try {
      final refreshToken = await _storage.getRefreshToken();
      if (refreshToken != null && refreshToken.isNotEmpty) {
        await _dio.post<dynamic>(
          '/auth/logout',
          data: {'refreshToken': refreshToken},
        );
      }
    } catch (_) {
      // Ignore network errors on logout
    } finally {
      await _storage.clearAll();
    }
  }
}
