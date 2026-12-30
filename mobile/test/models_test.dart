import 'package:capsule/data/models/claim_request_model.dart';
import 'package:capsule/data/models/medicine_listing_model.dart';
import 'package:capsule/data/models/prescription_model.dart';
import 'package:capsule/data/models/user_model.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('Models JSON Serialization & Safe Enum Parsing Tests', () {
    test('UserModel fromJson/toJson roundtrip and unknown enum fallback', () {
      final json = {
        'id': 'user-100',
        'name': 'Kavindu Silva',
        'email': 'kavindu@example.com',
        'phone': '+94771234567',
        'nic': '951234567V',
        'roles': ['PATIENT', 'UNKNOWN_ROLE'],
        'status': 'UNKNOWN_STATUS',
        'district': 'Kandy',
      };

      final model = UserModel.fromJson(json);
      expect(model.id, equals('user-100'));
      expect(model.name, equals('Kavindu Silva'));
      // Unknown enum fell back safely without crashing
      expect(model.roles.contains(UserRole.patient), isTrue);
      expect(model.status, equals(UserStatus.pending));

      final outputJson = model.toJson();
      expect(outputJson['email'], equals('kavindu@example.com'));
      expect(outputJson['district'], equals('Kandy'));
    });

    test('MedicineListingModel fromJson/toJson roundtrip', () {
      final json = {
        'id': 'med-101',
        'donorId': 'donor-1',
        'donorDisplayName': 'Nevini',
        'genericName': 'Metformin',
        'brandName': 'Glucophage',
        'strength': '500 mg',
        'dosageForm': 'Tablet',
        'quantity': 60,
        'unit': 'tablets',
        'batchNumber': 'B-9988',
        'expiryDate': '2026-10-31T00:00:00.000Z',
        'packaging': 'sealed',
        'district': 'Colombo',
        'offerType': 'DONATE',
        'status': 'LISTED',
      };

      final listing = MedicineListingModel.fromJson(json);
      expect(listing.id, equals('med-101'));
      expect(listing.genericName, equals('Metformin'));
      expect(listing.status, equals(ListingStatus.listed));
      expect(listing.offerType, equals(OfferType.donate));

      final serialized = listing.toJson();
      expect(serialized['genericName'], equals('Metformin'));
      expect(serialized['status'], equals('LISTED'));
    });

    test('PrescriptionModel fromJson/toJson roundtrip and item parsing', () {
      final json = {
        'id': 'rx-201',
        'patientId': 'patient-1',
        'patientName': 'Nimal Perera',
        'items': [
          {
            'genericName': 'Amoxicillin',
            'strength': '500 mg',
            'dosageForm': 'Capsule',
            'quantityNeeded': 20,
            'quantityClaimed': 0,
          }
        ],
        'status': 'APPROVED',
        'urgency': 'URGENT',
        'doctorConfirmation': 'CONFIRMED',
      };

      final rx = PrescriptionModel.fromJson(json);
      expect(rx.id, equals('rx-201'));
      expect(rx.items.length, equals(1));
      expect(rx.items.first.genericName, equals('Amoxicillin'));
      expect(rx.status, equals(PrescriptionStatus.approved));
      expect(rx.urgency, equals(UrgencyLevel.urgent));

      final serialized = rx.toJson();
      expect(serialized['status'], equals('APPROVED'));
    });

    test('ClaimRequestModel fromJson/toJson roundtrip & patient masking', () {
      final json = {
        'id': 'claim-301',
        'patientId': 'user-1',
        'patientLabel': 'Patient #A3F2',
        'listingId': 'med-101',
        'medicineLabel': 'Metformin 500 mg',
        'quantity': 30,
        'status': 'REQUESTED',
        'deliveryMethod': 'pickup',
      };

      final claim = ClaimRequestModel.fromJson(json);
      expect(claim.id, equals('claim-301'));
      expect(claim.patientLabel, equals('Patient #A3F2'));
      // Masked patient label does not expose raw patient name or NIC
      expect(claim.patientLabel, isNot(contains('Nimal')));
      expect(claim.status, equals(ClaimStatus.requested));

      final serialized = claim.toJson();
      expect(serialized['patientLabel'], equals('Patient #A3F2'));
      expect(serialized['status'], equals('REQUESTED'));
    });
  });
}
