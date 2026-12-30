import 'package:flutter/foundation.dart';
import '../../../data/models/user_model.dart';
import '../../../data/repositories/auth_repository.dart';

/// Controller managing user profile details, role display, and session logout.
class ProfileController extends ChangeNotifier {
  final AuthRepository authRepository;
  UserModel? _user;
  bool _isLoading = false;

  ProfileController({required this.authRepository});

  UserModel? get user => _user;
  bool get isLoading => _isLoading;

  Future<void> loadProfile() async {
    _isLoading = true;
    notifyListeners();
    _user = await authRepository.getCurrentUser();
    _isLoading = false;
    notifyListeners();
  }

  Future<void> logout() async {
    await authRepository.logout();
    _user = null;
    notifyListeners();
  }
}
