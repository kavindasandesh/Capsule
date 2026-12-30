import 'package:capsule/core/network/api_error.dart';
import 'package:capsule/core/network/dio_client.dart';
import 'package:capsule/data/models/catalog_medicine_model.dart';
import 'package:capsule/data/models/claim_request_model.dart';
import 'package:capsule/data/models/medicine_listing_model.dart';
import 'package:capsule/data/models/notification_model.dart';
import 'package:capsule/data/models/prescription_model.dart';
import 'package:capsule/data/models/user_model.dart';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('Spring Boot Backend Contract Compatibility Tests', () {
    test('DioClient.extractList handles bare arrays, PageResponse content, and data envelopes', () {
      expect(DioClient.extractList([1, 2, 3]), equals([1, 2, 3]));
      expect(
        DioClient.extractList({'content': ['a', 'b'], 'totalElements': 2}),
        equals(['a', 'b']),
      );
      expect(DioClient.extractList({'data': ['x']}), equals(['x']));
      expect(DioClient.extractList({'items': ['y']}), equals(['y']));
    });

    test('DioClient strength & dosageForm helpers match backend validators', () {
      expect(
        DioClient.formatBackendStrength(strengthValue: 10.000000, strengthUnit: 'MG'),
        equals('10 mg'),
      );
      expect(
        DioClient.formatBackendStrength(strengthLabel: '24mg/26mg'),
        equals('24mg/26mg'),
      );
      expect(
        DioClient.buildStrengthPayload('400 mg'),
        equals({'strengthValue': 400.0, 'strengthUnit': 'mg'}),
      );
      expect(
        DioClient.buildStrengthPayload('24 mg / 26 mg', isCombination: true),
        equals({'strengthLabel': '24mg/26mg'}),
      );
      expect(DioClient.mapDosageFormToApi('SC Pen'), equals('SC_PEN'));
      expect(DioClient.defaultQuantityUnitForDosageForm('SC_PEN'), equals('PEN'));
      expect(DioClient.defaultQuantityUnitForDosageForm('TABLET'), equals('TABLET'));
    });

    test('UserModel parses Spring Boot UserResponse (including PHARMACY donorType)', () {
      final pharmacyJson = {
        'id': '11111111-1111-1111-1111-111111111111',
        'email': 'pharmacy1@demo.capsule.test',
        'fullName': 'Lanka Care Pharmacy',
        'phone': '+94771234567',
        'role': 'DONOR',
        'donorType': 'PHARMACY',
        'district': 'Colombo',
        'verificationStatus': 'APPROVED',
        'pharmacyName': 'Lanka Care Pharmacy',
        'createdAt': '2026-12-01T10:00:00Z',
      };
      final user = UserModel.fromJson(pharmacyJson);
      expect(user.name, equals('Lanka Care Pharmacy'));
      expect(user.activeRole, equals(UserRole.pharmacy));
      expect(user.status, equals(UserStatus.approved));
      expect(user.donorType, equals('PHARMACY'));
    });

    test('MedicineListingModel parses MatchedListingResponse and ListingResponse', () {
      final matchedJson = {
        'listingId': '22222222-2222-2222-2222-222222222222',
        'catalogId': '33333333-3333-3333-3333-333333333333',
        'catalogCode': 'CVD-04',
        'medicineName': 'Rivaroxaban',
        'handlingClass': 'A',
        'dosageForm': 'TABLET',
        'strengthValue': 10.000000,
        'strengthUnit': 'MG',
        'quantityAvailable': 28,
        'quantityTotal': 30,
        'quantityUnit': 'TABLET',
        'batchNumber': 'RIV-2026',
        'expiryDate': '2028-06-30',
        'listingType': 'DONATE',
        'packagingSealed': true,
        'donorType': 'PHARMACY',
        'donorDistrict': 'Colombo',
        'pharmacyName': 'Lanka Care Pharmacy',
        'distanceKm': 3.4,
        'photoFileIds': ['44444444-4444-4444-4444-444444444444'],
      };
      final listing = MedicineListingModel.fromJson(matchedJson);
      expect(listing.id, equals('22222222-2222-2222-2222-222222222222'));
      expect(listing.catalogId, equals('33333333-3333-3333-3333-333333333333'));
      expect(listing.genericName, equals('Rivaroxaban'));
      expect(listing.strength, equals('10 mg'));
      expect(listing.dosageForm, equals('Tablet'));
      expect(listing.quantity, equals(28));
      expect(listing.unit, equals('tablets'));
      expect(listing.status, equals(ListingStatus.listed));
      expect(listing.donorDisplayName, equals('Lanka Care Pharmacy'));
      expect(listing.imageUrls, equals(['44444444-4444-4444-4444-444444444444']));
    });

    test('PrescriptionModel parses backend PrescriptionResponse and DoctorConfirmationResponse', () {
      final rxJson = {
        'id': '55555555-5555-5555-5555-555555555555',
        'patientId': '66666666-6666-6666-6666-666666666666',
        'status': 'APPROVED',
        'issuedDate': '2026-12-01',
        'validUntil': '2027-05-30',
        'urgent': true,
        'fileIds': ['77777777-7777-7777-7777-777777777777'],
        'items': [
          {
            'id': '88888888-8888-8888-8888-888888888888',
            'catalogId': '33333333-3333-3333-3333-333333333333',
            'genericName': 'Rivaroxaban',
            'strengthValue': 10.0,
            'strengthUnit': 'MG',
            'dosageForm': 'TABLET',
            'quantity': 30,
            'quantityUnit': 'TABLET',
          },
        ],
      };
      final rx = PrescriptionModel.fromJson(rxJson);
      expect(rx.isApproved, isTrue);
      expect(rx.isUrgent, isTrue);
      expect(rx.imageUrls.first, equals('77777777-7777-7777-7777-777777777777'));
      expect(rx.items.first.id, equals('88888888-8888-8888-8888-888888888888'));
      expect(rx.items.first.strength, equals('10 mg'));

      final docConfJson = {
        'id': '99999999-9999-9999-9999-999999999999',
        'targetType': 'PRESCRIPTION',
        'targetId': '55555555-5555-5555-5555-555555555555',
        'status': 'PENDING',
        'patientPublicAlias': 'PT-A1B2C3',
        'fileIds': ['77777777-7777-7777-7777-777777777777'],
        'medicineName': 'Bosentan',
        'strength': '125 mg',
        'quantity': 30,
      };
      final docRx = PrescriptionModel.fromDoctorConfirmationJson(docConfJson);
      expect(docRx.id, equals('99999999-9999-9999-9999-999999999999'));
      expect(docRx.patientName, equals('PT-A1B2C3'));
      expect(docRx.imageUrls, equals(['77777777-7777-7777-7777-777777777777']));
    });

    test('ClaimRequestModel and NotificationModel parse backend DTOs cleanly', () {
      final claimJson = {
        'id': 'aaaa-1111',
        'listingId': 'bbbb-2222',
        'patientPublicAlias': 'PT-88412A',
        'medicineName': 'Rivaroxaban',
        'strengthValue': 10,
        'strengthUnit': 'MG',
        'quantityRequested': 15,
        'status': 'ADMIN_APPROVED',
        'prescriptionUrgent': true,
        'handoverNote': 'Collect at Colombo desk',
        'createdAt': '2026-12-10T09:00:00Z',
      };
      final claim = ClaimRequestModel.fromJson(claimJson);
      expect(claim.patientLabel, equals('PT-88412A'));
      expect(claim.medicineLabel, equals('Rivaroxaban 10 mg'));
      expect(claim.quantity, equals(15));
      expect(claim.status, equals(ClaimStatus.approved));
      expect(claim.isUrgent, isTrue);
      expect(claim.notes, equals('Collect at Colombo desk'));

      final notifJson = {
        'id': 'cccc-3333',
        'title': 'Claim Approved',
        'message': 'Your claim was approved.',
        'type': 'HANDOVER_ARRANGED',
        'referenceId': 'aaaa-1111',
        'readAt': null,
        'createdAt': '2026-12-10T10:00:00Z',
      };
      final notif = NotificationModel.fromJson(notifJson);
      expect(notif.body, equals('Your claim was approved.'));
      expect(notif.isRead, isFalse);
      expect(notif.type, equals(NotificationType.claimHandoverReady));

      final cat = CatalogMedicineModel.fromJson({
        'id': 'cat-1',
        'code': 'CVD-01',
        'genericName': 'Sacubitril/valsartan',
        'displayName': 'Sacubitril/valsartan',
        'category': 'Cardiovascular',
        'handlingClass': 'A',
        'nmraStatus': 'REGISTERED',
        'combination': true,
        'active': true,
        'allowedDosageForms': ['TABLET'],
      });
      expect(cat.isCombination, isTrue);
      expect(cat.isRestrictedForDonation, isFalse);
    });

    test('ApiError surfaces backend validationErrors cleanly', () {
      final err = ApiError.fromDioException(
        DioException(
          requestOptions: RequestOptions(path: '/auth/register'),
          type: DioExceptionType.badResponse,
          response: Response(
            requestOptions: RequestOptions(path: '/auth/register'),
            statusCode: 400,
            data: {
              'status': 400,
              'error': 'Bad Request',
              'message': 'Validation failed for input data',
              'validationErrors': {
                'password': 'Password must be at least 10 characters long',
              },
            },
          ),
        ),
      );
      expect(err.statusCode, equals(400));
      expect(err.message, contains('10 characters'));
      expect(err.fieldErrors['password'], isNotNull);
    });
  });
}
