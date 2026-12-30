import 'package:flutter/foundation.dart';
import '../../core/network/dio_client.dart';
import '../../data/models/admin_user_model.dart';
import '../../data/repositories/api_admin_auth_repository.dart';

/// Holds authenticated administrator session state for GoRouter guards & UI.
class AdminAuthController extends ChangeNotifier {
  final ApiAdminAuthRepository _authRepository;

  AdminAuthController({ApiAdminAuthRepository? authRepository})
      : _authRepository = authRepository ?? ApiAdminAuthRepository() {
    DioClient.instance.authInterceptor.onSessionExpired = _handleSessionExpired;
  }

  AdminUserModel? _currentAdmin;
  bool _isRestoring = true;
  bool _isLoading = false;
  String? _errorMessage;

  AdminUserModel? get currentAdmin => _currentAdmin;
  bool get isAuthenticated => _currentAdmin != null;
  bool get isRestoring => _isRestoring;
  bool get isLoading => _isLoading;
  String? get errorMessage => _errorMessage;

  void _handleSessionExpired() {
    if (_currentAdmin != null) {
      _currentAdmin = null;
      _errorMessage = 'Your session expired. Please sign in again.';
      notifyListeners();
    }
  }

  Future<void> restoreSession() async {
    _isRestoring = true;
    notifyListeners();
    try {
      _currentAdmin = await _authRepository.restoreSession();
    } catch (_) {
      _currentAdmin = null;
    } finally {
      _isRestoring = false;
      notifyListeners();
    }
  }

  Future<bool> login(String email, String password) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      _currentAdmin = await _authRepository.login(
        email: email,
        password: password,
      );
      _isLoading = false;
      notifyListeners();
      return true;
    } catch (e) {
      _errorMessage = e.toString();
      _isLoading = false;
      notifyListeners();
      return false;
    }
  }

  Future<void> logout() async {
    _isLoading = true;
    notifyListeners();
    await _authRepository.logout();
    _currentAdmin = null;
    _errorMessage = null;
    _isLoading = false;
    notifyListeners();
  }
}
