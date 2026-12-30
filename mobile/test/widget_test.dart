import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:capsule/core/config/env.dart';
import 'package:capsule/core/router/app_router.dart';
import 'package:capsule/core/utils/validators.dart';
import 'package:capsule/data/models/claim_request_model.dart';
import 'package:capsule/data/models/medicine_listing_model.dart';
import 'package:capsule/data/models/prescription_model.dart';
import 'package:capsule/data/models/user_model.dart';
import 'package:capsule/data/repositories/mock_auth_repository.dart';
import 'package:capsule/data/repositories/mock_claim_repository.dart';
import 'package:capsule/data/repositories/mock_medicine_repository.dart';
import 'package:capsule/data/repositories/mock_prescription_repository.dart';
import 'package:capsule/features/auth/controllers/auth_controller.dart';
import 'package:capsule/features/auth/screens/welcome_screen.dart';
import 'package:capsule/features/doctor/controllers/doctor_controller.dart';
import 'package:capsule/features/donor/controllers/donor_controller.dart';

void main() {
  testWidgets('WelcomeScreen renders branding and buttons',
      (WidgetTester tester) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: WelcomeScreen(),
      ),
    );

    expect(find.text('Get started'), findsOneWidget);
    expect(find.text('I already have an account'), findsOneWidget);
  });

  group('Phase 2: Business Rules & Data Layer Tests', () {
    test('Minimum shelf life rule rejects or flags medicines with < 6 months remaining', () {
      final validListing = MedicineListingModel(
        id: 'med-valid',
        donorId: 'donor-1',
        genericName: 'Imatinib mesylate',
        strength: '400 mg',
        quantity: 30,
        expiryDate: DateTime.now().add(const Duration(days: 200)), // > 6 months
      );

      final shortLifeListing = MedicineListingModel(
        id: 'med-short',
        donorId: 'donor-1',
        genericName: 'Amoxicillin',
        strength: '500 mg',
        quantity: 15,
        expiryDate: DateTime.now().add(const Duration(days: 60)), // ~2 months
      );

      expect(validListing.meetsMinShelfLife, isTrue);
      expect(shortLifeListing.meetsMinShelfLife, isFalse);
    });

    test('Prescription validity is bounded to 30 days', () {
      final validPrescription = PrescriptionModel(
        id: 'rx-1',
        patientId: 'patient-1',
        patientName: 'Nimal Perera',
        prescriptionDate: DateTime.now(),
        expiresAt: DateTime.now().add(Duration(days: Env.prescriptionValidityDays)),
      );

      final expiredPrescription = PrescriptionModel(
        id: 'rx-2',
        patientId: 'patient-1',
        patientName: 'Nimal Perera',
        prescriptionDate: DateTime.now().subtract(const Duration(days: 40)),
        expiresAt: DateTime.now().subtract(const Duration(days: 10)),
      );

      expect(validPrescription.isExpired, isFalse);
      expect(expiredPrescription.isExpired, isTrue);
    });

    test('ClaimStatus state machine enforces valid lifecycle transitions', () {
      expect(ClaimStatus.requested.canTransitionTo(ClaimStatus.adminReview), isTrue);
      expect(ClaimStatus.adminReview.canTransitionTo(ClaimStatus.approved), isTrue);
      expect(ClaimStatus.approved.canTransitionTo(ClaimStatus.handedOver), isTrue);
      expect(ClaimStatus.handedOver.canTransitionTo(ClaimStatus.completed), isTrue);

      // Invalid transitions
      expect(ClaimStatus.requested.canTransitionTo(ClaimStatus.completed), isFalse);
      expect(ClaimStatus.completed.canTransitionTo(ClaimStatus.approved), isFalse);
    });

    test('Smart matching exact criteria & ranking order', () async {
      final repo = MockMedicineRepository();
      final matches = await repo.getMatches(
        genericName: 'Imatinib mesylate',
        strength: '400 mg',
        dosageForm: 'Tablet',
        district: 'Colombo',
        neededQuantity: 30,
      );

      expect(matches.length, equals(3));
      // First match should cover full quantity (30 pcs) at shortest distance (3.2 km - Lanka Care Pharmacy)
      expect(matches.first.donorDisplayName, equals('Lanka Care Pharmacy'));
      expect(matches.first.quantity, greaterThanOrEqualTo(30));

      // Partial quantity (20 tablets) is ranked last
      expect(matches.last.quantity, equals(20));
      expect(matches.last.offerType, equals(OfferType.fairPrice));
    });

    test('Donor privacy: claims mask patient identity with patientLabel', () async {
      final claimRepo = MockClaimRepository();
      final newClaim = await claimRepo.submitClaim(
        patientId: 'user-001',
        listingId: 'med-101',
        medicineLabel: 'Imatinib 400 mg',
        quantity: 30,
      );

      expect(newClaim.patientLabel, startsWith('Patient #P-'));
      expect(newClaim.patientLabel, isNot(contains('Nimal')));
      expect(newClaim.deliveryMethod, equals('pickup'));
    });
  });

  group('Phase 3: State Management & Navigation Guard Tests', () {
    test('AuthController authenticates user and updates state', () async {
      final authRepo = MockAuthRepository();
      final authController = AuthController(authRepository: authRepo);

      expect(authController.isAuthenticated, isFalse);
      expect(authController.currentUser, isNull);

      final success = await authController.login('nimal@example.com', 'password123');
      expect(success, isTrue);
      expect(authController.isAuthenticated, isTrue);
      expect(authController.currentUser?.email, equals('nimal@example.com'));
      expect(authController.currentUser?.role, equals(UserRole.patient));
    });

    testWidgets('AppRouter redirects unauthenticated users to welcome screen', (tester) async {
      final authRepo = MockAuthRepository();
      final authController = AuthController(authRepository: authRepo);
      final router = AppRouter.create(authController);

      await tester.pumpWidget(
        MaterialApp.router(
          routerConfig: router,
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Get started'), findsOneWidget);
    });
  });

  group('Phase 4: Screen Controllers & Form Validation Tests', () {
    test('Sri Lankan phone and NIC validators enforce correct patterns', () {
      expect(Validators.validatePhone('+94 77 123 4567'), isNull);
      expect(Validators.validatePhone('0712345678'), isNull);
      expect(Validators.validatePhone('12345'), isNotNull);

      // Old NIC (9 digits + V/X) and New NIC (12 digits)
      expect(Validators.validateNic('891234567V'), isNull);
      expect(Validators.validateNic('199512345678'), isNull);
      expect(Validators.validateNic('ABC1234'), isNotNull);

      // Password: min 8 chars, at least one letter and one digit
      expect(Validators.validatePassword('pass1234'), isNull);
      expect(Validators.validatePassword('short1'), isNotNull);
      expect(Validators.validatePassword('lettersletters'), isNotNull);
    });

    test('DonorController creates a listing and updates donor dashboard state', () async {
      final medRepo = MockMedicineRepository();
      final claimRepo = MockClaimRepository();
      final donorCtrl = DonorController(
        medicineRepository: medRepo,
        claimRepository: claimRepo,
      );

      final listing = MedicineListingModel(
        id: 'med-new-1',
        donorId: 'user-002',
        donorDisplayName: 'Nevini Fernando',
        genericName: 'Ciprofloxacin',
        strength: '500 mg',
        quantity: 20,
        expiryDate: DateTime.now().add(const Duration(days: 300)),
      );

      final created = await donorCtrl.createListing(listing);
      expect(created, isTrue);
      expect(donorCtrl.lastCreatedListing?.genericName, equals('Ciprofloxacin'));
      expect(donorCtrl.myDonations.any((m) => m.genericName == 'Ciprofloxacin'), isTrue);
    });

    test('DoctorController loads requests and records clinical confirmation', () async {
      final rxRepo = MockPrescriptionRepository();
      final doctorCtrl = DoctorController(prescriptionRepository: rxRepo);

      await doctorCtrl.loadConfirmationRequests('user-004');
      expect(doctorCtrl.pendingVerifications.isNotEmpty, isTrue);

      final rxId = doctorCtrl.pendingVerifications.first.id;
      final responded = await doctorCtrl.respondToConfirmation(
        prescriptionId: rxId,
        doctorId: 'user-004',
        doctorName: 'Dr. Sarah Connor',
        isApproved: true,
        comment: 'Dosage appropriate for patient weight.',
      );

      expect(responded, isTrue);
      expect(doctorCtrl.pendingVerifications.any((p) => p.id == rxId), isFalse);
    });
  });
}
