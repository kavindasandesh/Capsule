import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../../core/storage/secure_token_storage.dart';
import '../models/user_model.dart';
import 'auth_repository.dart';

/// Remote REST implementation of [AuthRepository] backed by Spring Boot `/api/v1/auth` & `/api/v1/users`.
class ApiAuthRepository implements AuthRepository {
  final Dio _dio;
  final SecureTokenStorage _tokenStorage;

  ApiAuthRepository({
    Dio? dio,
    SecureTokenStorage? tokenStorage,
  })  : _dio = dio ?? DioClient.instance.dio,
        _tokenStorage = tokenStorage ?? SecureTokenStorage.instance;

  @override
  Future<UserModel> login({
    required String email,
    required String password,
  }) async {
    try {
      final response = await _dio.post<dynamic>(
        '/auth/login',
        data: {'email': email.trim(), 'password': password},
      );
      final data = DioClient.extractMap(response.data);
      final userJson = (data['user'] is Map<String, dynamic>)
          ? data['user'] as Map<String, dynamic>
          : data;
      var user = UserModel.fromJson(userJson);

      // Mobile app has no Admin UI: refuse ADMIN logins clearly
      if (user.activeRole == UserRole.admin || user.hasRole(UserRole.admin)) {
        await _tokenStorage.clearAll();
        throw ApiError(
          statusCode: 403,
          code: 'ADMIN_WEB_ONLY',
          message:
              'Admin accounts are not supported on the mobile app. Please use the CAPSULE Admin Web Panel.',
        );
      }

      final accessToken = (data['accessToken'] ?? data['token'])?.toString();
      final refreshToken = data['refreshToken']?.toString();
      if (accessToken != null && accessToken.isNotEmpty) {
        await _tokenStorage.saveTokens(
          accessToken: accessToken,
          refreshToken: refreshToken,
          userId: user.id,
        );
      }

      // If user is PENDING, check whether verification documents have already been uploaded
      if (user.status == UserStatus.pending) {
        final hasDocs = await _hasUploadedVerificationDocs(user);
        user = user.copyWith(hasUploadedVerificationDocs: hasDocs);
      }

      return user;
    } on ApiError {
      rethrow;
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<UserModel> register({
    required String name,
    required String email,
    required String password,
    required UserRole role,
    String? phone,
    String? district,
    String? nic,
    String? slmcNumber,
    String? pharmacyName,
    String? pharmacyRegistrationNumber,
    String? pharmacyLicenseNumber,
  }) async {
    try {
      final isPharmacy = role == UserRole.pharmacy;
      final isDonor = role == UserRole.donor || isPharmacy;

      final payload = <String, dynamic>{
        'fullName': name.trim(),
        'email': email.trim(),
        'password': password,
        'role': isPharmacy ? 'DONOR' : role.toApi(),
        if (isDonor) 'donorType': isPharmacy ? 'PHARMACY' : 'INDIVIDUAL',
        if (phone != null && phone.trim().isNotEmpty) 'phone': phone.trim(),
        if (district != null && district.trim().isNotEmpty) 'district': district.trim(),
        if (nic != null && nic.trim().isNotEmpty) 'nicNumber': nic.trim().toUpperCase(),
        if (role == UserRole.doctor && slmcNumber != null && slmcNumber.trim().isNotEmpty)
          'doctorCouncilRegNo': slmcNumber.trim(),
        if (isPharmacy) ...{
          'pharmacyName': (pharmacyName != null && pharmacyName.trim().isNotEmpty)
              ? pharmacyName.trim()
              : name.trim(),
          'pharmacyRegistrationNo':
              (pharmacyRegistrationNumber != null && pharmacyRegistrationNumber.trim().isNotEmpty)
                  ? pharmacyRegistrationNumber.trim()
                  : (pharmacyLicenseNumber?.trim() ?? 'REG-PENDING'),
          'pharmacyLicenseNo': pharmacyLicenseNumber?.trim() ?? '',
        },
      };

      await _dio.post<dynamic>('/auth/register', data: payload);

      // Backend `/auth/register` returns 201 UserResponse (no tokens).
      // Immediately log in so the user holds valid JWTs to upload NIC/licence files on the next screen.
      return await login(email: email, password: password);
    } on ApiError {
      rethrow;
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<UserModel?> getCurrentUser() async {
    final hasToken = await _tokenStorage.hasAccessToken();
    if (!hasToken) return null;

    try {
      final response = await _dio.get<dynamic>('/users/me');
      final raw = DioClient.extractMap(response.data);
      final userJson =
          (raw['user'] is Map<String, dynamic>) ? raw['user'] as Map<String, dynamic> : raw;
      var user = UserModel.fromJson(userJson);

      if (user.activeRole == UserRole.admin || user.hasRole(UserRole.admin)) {
        await _tokenStorage.clearAll();
        return null;
      }

      if (user.status == UserStatus.pending) {
        final hasDocs = await _hasUploadedVerificationDocs(user);
        user = user.copyWith(hasUploadedVerificationDocs: hasDocs);
      }

      return user;
    } on DioException catch (e) {
      if (e.response?.statusCode == 401) {
        await _tokenStorage.clearAll();
        return null;
      }
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<void> logout() async {
    try {
      final refreshToken = await _tokenStorage.getRefreshToken();
      if (refreshToken != null && refreshToken.isNotEmpty) {
        await _dio.post<dynamic>(
          '/auth/logout',
          data: {'refreshToken': refreshToken},
        );
      }
    } catch (_) {
      // Ignore network failure on logout
    } finally {
      await _tokenStorage.clearAll();
    }
  }

  @override
  Future<UserModel> submitVerification({
    required String userId,
    String? nic,
    String? nicPhotoUrl,
    String? nicBackPhotoUrl,
    String? slmcNumber,
    String? pharmacyName,
    String? pharmacyLicenseNumber,
    String? pharmacyLicensePhotoUrl,
  }) async {
    try {
      // 2-step backend file upload via POST /api/v1/files
      if (nicPhotoUrl != null && DioClient.isLocalFile(nicPhotoUrl)) {
        await DioClient.uploadFile(_dio, localPath: nicPhotoUrl, purpose: 'NIC');
      }
      if (nicBackPhotoUrl != null && DioClient.isLocalFile(nicBackPhotoUrl)) {
        await DioClient.uploadFile(_dio, localPath: nicBackPhotoUrl, purpose: 'NIC');
      }
      if (pharmacyLicensePhotoUrl != null &&
          DioClient.isLocalFile(pharmacyLicensePhotoUrl)) {
        await DioClient.uploadFile(
          _dio,
          localPath: pharmacyLicensePhotoUrl,
          purpose: 'PHARMACY_LICENSE',
        );
      }

      // Fetch current user; if REJECTED, call POST /api/v1/users/me/resubmit
      var current = await getCurrentUser();
      if (current != null && current.status == UserStatus.rejected) {
        final resubmitRes = await _dio.post<dynamic>('/users/me/resubmit');
        current = UserModel.fromJson(DioClient.extractMap(resubmitRes.data));
      }

      if (current == null) {
        throw ApiError(message: 'Session expired. Please sign in again.', statusCode: 401);
      }

      return current.copyWith(
        hasUploadedVerificationDocs: true,
        status: current.status == UserStatus.pending
            ? UserStatus.pendingReview
            : current.status,
      );
    } on ApiError {
      rethrow;
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<UserModel> simulateAdminApproval(String userId) async {
    throw ApiError(
      statusCode: 400,
      message:
          'Simulated approval is disabled in real API mode. Approve this user from the Admin Web Panel.',
    );
  }

  @override
  Future<UserModel?> refreshStatus() async {
    return getCurrentUser();
  }

  Future<bool> _hasUploadedVerificationDocs(UserModel user) async {
    try {
      final response = await _dio.get<dynamic>('/files/mine');
      final files = DioClient.extractList(response.data);
      final purposes = files
          .whereType<Map<String, dynamic>>()
          .map((f) => f['purpose']?.toString().toUpperCase())
          .toSet();
      if (user.activeRole == UserRole.pharmacy) {
        return purposes.contains('NIC') && purposes.contains('PHARMACY_LICENSE');
      }
      return purposes.contains('NIC');
    } catch (_) {
      return false;
    }
  }
}
