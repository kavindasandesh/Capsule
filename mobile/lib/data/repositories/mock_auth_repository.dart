import '../models/user_model.dart';
import 'auth_repository.dart';

/// Mock implementation of [AuthRepository] with realistic Sri Lankan users.
class MockAuthRepository implements AuthRepository {
  static final List<UserModel> _seedUsers = [
    // 1. Patient Nimal Perera (Colombo, Verified)
    UserModel(
      id: 'user-001',
      name: 'Nimal Perera',
      email: 'nimal.perera@example.com',
      roles: const [UserRole.patient],
      activeRole: UserRole.patient,
      phone: '+94 77 123 4567',
      district: 'Colombo',
      nic: '198512345678',
      status: UserStatus.approved,
      hasUploadedPrescription: true,
      createdAt: DateTime.now().subtract(const Duration(days: 30)),
    ),
    // 2. Individual Donor Nevini Fernando (Colombo, Verified)
    UserModel(
      id: 'user-002',
      name: 'Nevini Fernando',
      email: 'nevini.fernando@example.com',
      roles: const [UserRole.donor],
      activeRole: UserRole.donor,
      phone: '+94 71 987 6543',
      district: 'Colombo',
      nic: '199267891234',
      status: UserStatus.approved,
      medicinesShared: 12,
      patientsHelped: 9,
      createdAt: DateTime.now().subtract(const Duration(days: 60)),
    ),
    // 3. Pharmacy Donor Lanka Care Pharmacy (Colombo, Verified)
    UserModel(
      id: 'user-003',
      name: 'Lanka Care Pharmacy',
      email: 'lankacare@example.com',
      roles: const [UserRole.pharmacy],
      activeRole: UserRole.pharmacy,
      phone: '+94 11 234 5678',
      district: 'Colombo',
      pharmacyLicenseNumber: 'PH-COL-2022-441',
      status: UserStatus.approved,
      medicinesShared: 48,
      patientsHelped: 41,
      createdAt: DateTime.now().subtract(const Duration(days: 120)),
    ),
    // 4. Doctor Dr. Sarah Connor (Colombo, Verified)
    UserModel(
      id: 'user-004',
      name: 'Dr. Sarah Connor',
      email: 'dr.connor@example.com',
      roles: const [UserRole.doctor],
      activeRole: UserRole.doctor,
      phone: '+94 77 555 4321',
      district: 'Colombo',
      slmcNumber: 'SLMC-48291',
      status: UserStatus.approved,
      createdAt: DateTime.now().subtract(const Duration(days: 90)),
    ),
    // 5. Patient Kavindu Silva (Gampaha, Pending Review)
    UserModel(
      id: 'user-005',
      name: 'Kavindu Silva',
      email: 'kavindu@example.com',
      roles: const [UserRole.patient],
      activeRole: UserRole.patient,
      phone: '+94 76 345 6789',
      district: 'Gampaha',
      nic: '200114567890',
      status: UserStatus.pendingReview,
      hasUploadedPrescription: false,
      createdAt: DateTime.now().subtract(const Duration(hours: 3)),
    ),
  ];

  late final List<UserModel> _users = List.of(_seedUsers);
  UserModel? _currentUser = _seedUsers.first;

  @override
  Future<UserModel> login({
    required String email,
    required String password,
  }) async {
    await Future.delayed(const Duration(milliseconds: 400));
    if (password == 'wrongpassword') {
      throw Exception('Invalid credentials (401)');
    }
    final normalized = email.trim().toLowerCase();
    final match = _users.firstWhere(
      (u) => u.email.toLowerCase() == normalized,
      orElse: () {
        // Create an ad-hoc patient for new mock emails
        final newUser = UserModel(
          id: 'user-${DateTime.now().millisecondsSinceEpoch}',
          name: email.split('@').first,
          email: email,
          roles: const [UserRole.patient],
          activeRole: UserRole.patient,
          status: UserStatus.approved,
          district: 'Colombo',
          createdAt: DateTime.now(),
        );
        _users.add(newUser);
        return newUser;
      },
    );
    _currentUser = match;
    return match;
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
    await Future.delayed(const Duration(milliseconds: 500));
    final newUser = UserModel(
      id: 'user-${DateTime.now().millisecondsSinceEpoch}',
      name: name,
      email: email,
      roles: [role],
      activeRole: role,
      phone: phone,
      district: district ?? 'Colombo',
      nic: nic,
      slmcNumber: slmcNumber,
      pharmacyName: pharmacyName,
      registrationNumber: pharmacyRegistrationNumber ?? slmcNumber,
      pharmacyLicenseNumber: pharmacyLicenseNumber,
      status: UserStatus.pendingReview,
      createdAt: DateTime.now(),
    );
    _users.add(newUser);
    _currentUser = newUser;
    return newUser;
  }

  @override
  Future<UserModel?> getCurrentUser() async {
    return _currentUser;
  }

  @override
  Future<void> logout() async {
    await Future.delayed(const Duration(milliseconds: 150));
    _currentUser = null;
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
    await Future.delayed(const Duration(milliseconds: 400));
    final index = _users.indexWhere((u) => u.id == userId);
    final current = index != -1 ? _users[index] : _currentUser;
    if (current == null) throw Exception('User not found: $userId');

    // Mock: keep the local file paths so the demo can show the picked images.
    final updated = current.copyWith(
      nic: nic ?? current.nic,
      nicPhotoUrl: nicPhotoUrl ?? current.nicPhotoUrl,
      nicBackPhotoUrl: nicBackPhotoUrl ?? current.nicBackPhotoUrl,
      slmcNumber: slmcNumber ?? current.slmcNumber,
      pharmacyName: pharmacyName ?? current.pharmacyName,
      pharmacyLicenseNumber: pharmacyLicenseNumber ?? current.pharmacyLicenseNumber,
      pharmacyLicensePhotoUrl: pharmacyLicensePhotoUrl ?? current.pharmacyLicensePhotoUrl,
      status: UserStatus.pendingReview,
    );

    if (index != -1) _users[index] = updated;
    if (_currentUser?.id == userId) _currentUser = updated;
    return updated;
  }

  @override
  Future<UserModel> simulateAdminApproval(String userId) async {
    await Future.delayed(const Duration(milliseconds: 300));
    final index = _users.indexWhere((u) => u.id == userId);
    final current = index != -1 ? _users[index] : _currentUser;
    if (current == null) throw Exception('User not found: $userId');

    final updated = current.copyWith(
      status: UserStatus.approved,
      hasUploadedPrescription: true,
    );

    if (index != -1) _users[index] = updated;
    if (_currentUser?.id == userId) _currentUser = updated;
    return updated;
  }

  @override
  Future<UserModel?> refreshStatus() async {
    await Future.delayed(const Duration(milliseconds: 150));
    if (_currentUser == null) return null;
    final index = _users.indexWhere((u) => u.id == _currentUser!.id);
    if (index != -1) {
      _currentUser = _users[index];
    }
    return _currentUser;
  }
}
