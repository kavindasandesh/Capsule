import '../models/user_model.dart';

/// Contract for authentication and identity verification operations.
abstract class AuthRepository {
  Future<UserModel> login({
    required String email,
    required String password,
  });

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
  });

  Future<UserModel?> getCurrentUser();

  Future<void> logout();

  /// Submits identity documents for admin review.
  /// The `*PhotoUrl` values are local file paths when they come from the device:
  /// the mock stores them as-is, the API version uploads them as multipart files.
  Future<UserModel> submitVerification({
    required String userId,
    String? nic,
    String? nicPhotoUrl,
    String? nicBackPhotoUrl,
    String? slmcNumber,
    String? pharmacyName,
    String? pharmacyLicenseNumber,
    String? pharmacyLicensePhotoUrl,
  });

  Future<UserModel> simulateAdminApproval(String userId);

  Future<UserModel?> refreshStatus();
}
