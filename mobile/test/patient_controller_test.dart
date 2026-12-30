import 'package:capsule/data/models/prescription_model.dart';
import 'package:capsule/data/repositories/mock_claim_repository.dart';
import 'package:capsule/data/repositories/mock_medicine_repository.dart';
import 'package:capsule/data/repositories/mock_prescription_repository.dart';
import 'package:capsule/features/patient/controllers/patient_controller.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('PatientController Unit Tests', () {
    late MockMedicineRepository mockMedRepo;
    late MockPrescriptionRepository mockRxRepo;
    late MockClaimRepository mockClaimRepo;
    late PatientController patientController;

    setUp(() {
      mockMedRepo = MockMedicineRepository();
      mockRxRepo = MockPrescriptionRepository();
      mockClaimRepo = MockClaimRepository();
      patientController = PatientController(
        medicineRepository: mockMedRepo,
        prescriptionRepository: mockRxRepo,
        claimRepository: mockClaimRepo,
      );
    });

    test('Initial state is empty', () {
      expect(patientController.availableMedicines, isEmpty);
      expect(patientController.prescriptions, isEmpty);
      expect(patientController.claims, isEmpty);
      expect(patientController.isLoading, isFalse);
    });

    test('loadDashboardData loads medicines, prescriptions, and claims', () async {
      await patientController.loadDashboardData('user-001');

      expect(patientController.availableMedicines, isNotEmpty);
      expect(patientController.prescriptions, isNotEmpty);
      expect(patientController.claims, isNotEmpty);
      expect(patientController.activePrescription, isNotNull);
      expect(patientController.isLoading, isFalse);
    });

    test('searchMedicines filters available medicines', () async {
      await patientController.searchMedicines('Imatinib');

      expect(patientController.availableMedicines, isNotEmpty);
      for (final med in patientController.availableMedicines) {
        expect(med.genericName.toLowerCase(), contains('imatinib'));
      }
    });

    test('loadSmartMatches finds matching listings for a prescription item', () async {
      const item = PrescriptionItem(
        genericName: 'Imatinib mesylate',
        strength: '400 mg',
        dosageForm: 'Tablet',
        quantityNeeded: 30,
      );

      final matches = await patientController.loadSmartMatches(
        item: item,
        district: 'Colombo',
      );

      expect(matches, isNotEmpty);
      expect(patientController.currentMatches.length, equals(matches.length));
    });

    test('submitMedicineClaim submits claim and updates claims list', () async {
      await patientController.loadDashboardData('user-001');
      final initialCount = patientController.claims.length;

      final success = await patientController.submitMedicineClaim(
        patientId: 'user-001',
        listingId: 'med-101',
        medicineLabel: 'Imatinib 400 mg',
        quantity: 30,
      );

      expect(success, isTrue);
      expect(patientController.claims.length, equals(initialCount + 1));
      expect(patientController.claims.first.medicineLabel, equals('Imatinib 400 mg'));
    });

    test('submitPrescription uploads new prescription and prepends to list', () async {
      const item = PrescriptionItem(
        genericName: 'Ciprofloxacin',
        strength: '500 mg',
        dosageForm: 'Tablet',
        quantityNeeded: 14,
      );

      final success = await patientController.submitPrescription(
        patientId: 'user-001',
        patientName: 'Nimal Perera',
        imageUrls: ['/path/to/rx1.jpg'],
        items: const [item],
        urgency: UrgencyLevel.urgent,
      );

      expect(success, isTrue);
      expect(patientController.prescriptions.first.items.first.genericName, equals('Ciprofloxacin'));
      expect(patientController.activePrescription?.urgency, equals(UrgencyLevel.urgent));
    });
  });
}
