import 'package:capsule/data/models/user_model.dart';
import 'package:capsule/data/repositories/mock_auth_repository.dart';
import 'package:capsule/features/auth/controllers/auth_controller.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('AuthController Unit Tests', () {
    late MockAuthRepository mockAuthRepo;
    late AuthController authController;

    setUp(() {
      mockAuthRepo = MockAuthRepository();
      authController = AuthController(authRepository: mockAuthRepo);
    });

    test('Initial state is unauthenticated', () {
      expect(authController.isAuthenticated, isFalse);
      expect(authController.currentUser, isNull);
      expect(authController.errorMessage, isNull);
    });

    test('Login with valid credentials authenticates user', () async {
      final success = await authController.login('nimal.perera@example.com', 'password123');

      expect(success, isTrue);
      expect(authController.isAuthenticated, isTrue);
      expect(authController.currentUser?.email, equals('nimal.perera@example.com'));
      expect(authController.currentUser?.role, equals(UserRole.patient));
    });

    test('Login with invalid credentials sets error message', () async {
      final success = await authController.login('nimal.perera@example.com', 'wrongpassword');

      expect(success, isFalse);
      expect(authController.isAuthenticated, isFalse);
      expect(authController.errorMessage, isNotNull);
    });

    test('Registration creates user and updates auth state', () async {
      final success = await authController.register(
        name: 'Amali Perera',
        email: 'amali@example.com',
        password: 'Password123',
        role: UserRole.donor,
        phone: '+94779998877',
        district: 'Colombo',
        nic: '991234567V',
      );

      expect(success, isTrue);
      expect(authController.isAuthenticated, isTrue);
      expect(authController.currentUser?.email, equals('amali@example.com'));
      expect(authController.currentUser?.role, equals(UserRole.donor));
    });

    test('Submit verification updates status to pendingReview', () async {
      await authController.login('nimal.perera@example.com', 'password123');
      expect(authController.currentUser, isNotNull);

      final submitted = await authController.submitVerification(
        nicPhotoUrl: '/path/to/nic_front.jpg',
        nicBackPhotoUrl: '/path/to/nic_back.jpg',
      );

      expect(submitted, isTrue);
      expect(authController.currentUser?.status, equals(UserStatus.pendingReview));
    });

    test('Switching active role updates currentUser activeRole', () async {
      await authController.login('nevini.fernando@example.com', 'password123'); // Donor
      expect(authController.currentUser?.activeRole, equals(UserRole.donor));

      authController.switchActiveRole(UserRole.patient);
      expect(authController.currentUser?.activeRole, equals(UserRole.patient));
    });

    test('Logout clears authenticated session', () async {
      await authController.login('nimal.perera@example.com', 'password123');
      expect(authController.isAuthenticated, isTrue);

      await authController.logout();

      expect(authController.isAuthenticated, isFalse);
      expect(authController.currentUser, isNull);
    });
  });
}
