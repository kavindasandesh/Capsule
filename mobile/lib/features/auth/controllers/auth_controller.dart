import 'package:flutter/foundation.dart';
import '../../../core/network/api_error.dart';
import '../../../data/models/user_model.dart';
import '../../../data/repositories/auth_repository.dart';

/// State management controller for authentication and verification workflows.
class AuthController extends ChangeNotifier {
  final AuthRepository authRepository;

  AuthController({required this.authRepository});

  UserModel? _currentUser;
  bool _isLoading = false;
  String? _errorMessage;

  UserModel? get currentUser => _currentUser;
  UserStatus get status => _currentUser?.status ?? UserStatus.pending;
  bool get isLoading => _isLoading;
  String? get errorMessage => _errorMessage;
  bool get isAuthenticated => _currentUser != null;

  void clearError() {
    _errorMessage = null;
    notifyListeners();
  }

  /// Restores session on app startup if a token or session exists.
  Future<void> restoreSession() async {
    _setLoading(true);
    try {
      _currentUser = await authRepository.getCurrentUser();
    } catch (e) {
      debugPrint('Failed to restore session: $e');
      _currentUser = null;
    } finally {
      _setLoading(false);
    }
  }

  Future<bool> login(String email, String password) async {
    _setLoading(true);
    _errorMessage = null;
    try {
      _currentUser = await authRepository.login(
        email: email,
        password: password,
      );
      _setLoading(false);
      return true;
    } catch (e) {
      _errorMessage = _parseErrorMessage(e);
      _setLoading(false);
      return false;
    }
  }

  Future<bool> register({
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
    _setLoading(true);
    _errorMessage = null;
    try {
      _currentUser = await authRepository.register(
        name: name,
        email: email,
        password: password,
        role: role,
        phone: phone,
        district: district,
        nic: nic,
        slmcNumber: slmcNumber,
        pharmacyName: pharmacyName,
        pharmacyRegistrationNumber: pharmacyRegistrationNumber,
        pharmacyLicenseNumber: pharmacyLicenseNumber,
      );
      _setLoading(false);
      return true;
    } catch (e) {
      _errorMessage = _parseErrorMessage(e);
      _setLoading(false);
      return false;
    }
  }

  Future<bool> submitVerification({
    String? nic,
    String? nicPhotoUrl,
    String? nicBackPhotoUrl,
    String? slmcNumber,
    String? pharmacyName,
    String? pharmacyLicenseNumber,
    String? pharmacyLicensePhotoUrl,
  }) async {
    if (_currentUser == null) return false;
    _setLoading(true);
    _errorMessage = null;
    try {
      _currentUser = await authRepository.submitVerification(
        userId: _currentUser!.id,
        nic: nic,
        nicPhotoUrl: nicPhotoUrl,
        nicBackPhotoUrl: nicBackPhotoUrl,
        slmcNumber: slmcNumber,
        pharmacyName: pharmacyName,
        pharmacyLicenseNumber: pharmacyLicenseNumber,
        pharmacyLicensePhotoUrl: pharmacyLicensePhotoUrl,
      );
      _setLoading(false);
      return true;
    } catch (e) {
      _errorMessage = _parseErrorMessage(e);
      _setLoading(false);
      return false;
    }
  }

  /// Simulates admin approval for local prototyping & demoing review screens.
  Future<bool> simulateAdminApproval() async {
    if (_currentUser == null) return false;
    _setLoading(true);
    try {
      _currentUser = await authRepository.simulateAdminApproval(_currentUser!.id);
      _setLoading(false);
      return true;
    } catch (e) {
      _errorMessage = _parseErrorMessage(e);
      _setLoading(false);
      return false;
    }
  }

  /// Polls status update (used by admin review screen every 15 s).
  Future<void> refreshStatus() async {
    try {
      final updated = await authRepository.refreshStatus();
      if (updated != null && updated != _currentUser) {
        _currentUser = updated;
        notifyListeners();
      }
    } catch (e) {
      debugPrint('Failed to refresh user status: $e');
    }
  }

  /// Switches active role when multiple roles exist on an account or demo mode is active.
  void switchActiveRole(UserRole newRole) {
    if (_currentUser != null) {
      _currentUser = _currentUser!.copyWith(activeRole: newRole);
      notifyListeners();
    }
  }

  Future<void> logout() async {
    _setLoading(true);
    try {
      await authRepository.logout();
    } catch (_) {}
    _currentUser = null;
    _errorMessage = null;
    _setLoading(false);
  }

  /// Clears authenticated state when token refresh fails so GoRouter redirects to login.
  void handleSessionExpired() {
    if (_currentUser == null) return;
    _currentUser = null;
    _errorMessage = 'Your session expired. Please sign in again.';
    notifyListeners();
  }

  void _setLoading(bool value) {
    _isLoading = value;
    notifyListeners();
  }

  String _parseErrorMessage(Object error) {
    if (error is ApiError) {
      if (error.statusCode == 401) {
        return 'Invalid email or password. Please try again.';
      }
      return error.message;
    }
    final str = error.toString();
    if (str.contains('401') || str.contains('Invalid credentials')) {
      return 'Invalid email or password. Please try again.';
    }
    if (str.contains('locked') || str.contains('blocked')) {
      return 'Account is locked due to multiple failed attempts. Please contact support.';
    }
    return str.replaceAll('Exception:', '').trim();
  }
}
