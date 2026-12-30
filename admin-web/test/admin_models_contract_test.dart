import 'package:capsule_admin/core/network/api_error.dart';
import 'package:capsule_admin/data/models/admin_claim_model.dart';
import 'package:capsule_admin/data/models/admin_listing_model.dart';
import 'package:capsule_admin/data/models/admin_prescription_model.dart';
import 'package:capsule_admin/data/models/admin_user_model.dart';
import 'package:capsule_admin/data/models/catalog_medicine_model.dart';
import 'package:capsule_admin/data/models/dashboard_summary_models.dart';
import 'package:capsule_admin/data/models/paged_result.dart';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('Admin Web Panel — Spring Boot Contract Tests', () {
    test('PagedResult parses both PageResponse and raw Spring Page', () {
      final pageResponse = PagedResult.fromJson({
        'content': [
          {'id': 'u1', 'email': 'admin@capsule.lk', 'fullName': 'Admin', 'role': 'ADMIN', 'verificationStatus': 'APPROVED', 'blocked': false},
        ],
        'pageNumber': 1,
        'pageSize': 20,
        'totalElements': 21,
        'totalPages': 2,
        'first': false,
        'last': true,
      }, AdminUserModel.fromJson);

      expect(pageResponse.page, equals(1));
      expect(pageResponse.totalElements, equals(21));
      expect(pageResponse.content.first.isAdmin, isTrue);

      final springPage = PagedResult.fromJson({
        'content': [
          {
            'id': 'c1',
            'code': 'CVD-01',
            'genericName': 'Sacubitril/valsartan',
            'displayName': 'Sacubitril/valsartan',
            'category': 'Cardiovascular',
            'handlingClass': 'A',
            'nmraStatus': 'REGISTERED',
            'combination': true,
            'active': true,
            'allowedDosageForms': ['TABLET'],
          },
        ],
        'number': 0,
        'size': 20,
        'totalElements': 87,
        'totalPages': 5,
      }, CatalogMedicineModel.fromJson);

      expect(springPage.totalElements, equals(87));
      expect(springPage.content.first.combination, isTrue);
    });

    test('CatalogMedicineModel.toRequestJson emits exact Spring Boot keys (combination, no isCombination)', () {
      const item = CatalogMedicineModel(
        id: 'ignored-id',
        code: 'ONC-99',
        genericName: 'Imatinib mesylate',
        displayName: 'Imatinib',
        category: 'Oncology',
        handlingClass: 'A',
        nmraStatus: 'REGISTERED',
        combination: false,
        allowedDosageForms: ['TABLET'],
      );
      final req = item.toRequestJson();
      expect(req.containsKey('id'), isFalse);
      expect(req.containsKey('isCombination'), isFalse);
      expect(req['combination'], isFalse);
      expect(req['handlingClass'], equals('A'));
      expect(req['allowedDosageForms'], equals(['TABLET']));
    });

    test('AdminListingModel flags Class D special-risk verification requirement', () {
      final classD = AdminListingModel.fromJson({
        'id': 'l1',
        'donorId': 'd1',
        'catalogId': 'c1',
        'catalogCode': 'CVD-12',
        'medicineName': 'Bosentan',
        'handlingClass': 'D',
        'nmraStatus': 'UNKNOWN',
        'nmraWarning': true,
        'strengthValue': 62.5,
        'strengthUnit': 'MG',
        'dosageForm': 'TABLET',
        'quantityTotal': 30,
        'quantityReserved': 0,
        'quantityHandedOver': 0,
        'quantityAvailable': 30,
        'quantityUnit': 'TABLET',
        'listingType': 'DONATE',
        'status': 'PENDING',
        'specialRiskVerified': false,
        'photoFileIds': ['f1'],
      });
      expect(classD.needsSpecialRiskVerification, isTrue);
      expect(classD.nmraWarning, isTrue);
      expect(classD.strength, equals('62.5 mg'));
    });

    test('AdminClaimModel parses warnings and Class D doctor confirmation requirement', () {
      final claim = AdminClaimModel.fromJson({
        'id': 'cl-1',
        'prescriptionItemId': 'pi-1',
        'prescriptionId': 'p-1',
        'listingId': 'l-1',
        'patientId': 'u-1',
        'patientPublicAlias': 'PT-A1B2C3',
        'donorId': 'd-1',
        'medicineName': 'Bosentan',
        'catalogCode': 'CVD-12',
        'handlingClass': 'D',
        'dosageForm': 'TABLET',
        'strengthValue': 62.5,
        'strengthUnit': 'MG',
        'quantityRequested': 10,
        'quantityUnit': 'TABLET',
        'status': 'REQUESTED',
        'doctorConfirmationStatus': 'PENDING',
        'prescriptionUrgent': true,
        'warnings': ['Doctor confirmation still pending'],
      });
      expect(claim.requiresDoctorConfirmation, isTrue);
      expect(claim.warnings, hasLength(1));
    });

    test('DashboardSummaryModel aggregates the 4 backend summary reports', () {
      final dash = DashboardSummaryModel.fromReports(
        verifications: {
          'currentPendingCounts': {'users': 2, 'prescriptions': 3, 'listings': 4},
          'averageHoursToVerifyUsers': 1.5,
          'approvedPerDay': [
            {'date': '2026-12-10', 'count': 5},
          ],
        },
        listings: {
          'approvedExpiringWithin30Days': 1,
          'countsByHandlingClass': {'A': 6, 'D': 1},
        },
        handovers: {
          'claimsByStatus': {'REQUESTED': 2, 'COMPLETED': 4},
          'stuckClaims': [
            {'claimId': '11111111-2222-3333-4444-555555555555', 'ageHours': 400.0},
          ],
        },
        userReports: {'openCount': 1},
      );
      expect(dash.pendingUsers, equals(2));
      expect(dash.pendingClaims, equals(2));
      expect(dash.openUserReports, equals(1));
      expect(dash.stuckClaims, hasLength(1));
    });

    test('ApiError surfaces Spring Boot validationErrors', () {
      final err = ApiError.fromDioException(
        DioException(
          requestOptions: RequestOptions(path: '/admin/catalog'),
          type: DioExceptionType.badResponse,
          response: Response(
            requestOptions: RequestOptions(path: '/admin/catalog'),
            statusCode: 400,
            data: {
              'status': 400,
              'error': 'Bad Request',
              'message': 'Validation failed for input data',
              'validationErrors': {'code': 'Code is required'},
            },
          ),
        ),
      );
      expect(err.message, contains('Code is required'));
    });

    test('AdminPrescriptionModel and AdminListingModel parse advisory ocrResult', () {
      final ocrJson = {
        'verdict': 'PASS',
        'ocrAvailable': true,
        'confidence': 0.99,
        'advisoryNotice': 'Automated OCR suggestion only.',
        'fields': [
          {
            'field': 'generic_name',
            'enteredValue': 'Imatinib',
            'foundValue': 'Imatinib',
            'score': 1.0,
            'match': true,
            'status': 'MATCH',
            'note': 'Exact match',
          },
        ],
        'reasons': ['All required fields matched.'],
        'warnings': ['Mild glare detected'],
        'processingTimeMs': 1520,
      };

      final rx = AdminPrescriptionModel.fromJson({
        'id': 'rx-1',
        'patientId': 'p-1',
        'status': 'PENDING',
        'ocrResult': ocrJson,
      });
      expect(rx.ocrResult, isNotNull);
      expect(rx.ocrResult!.verdict, equals('PASS'));
      expect(rx.ocrResult!.ocrAvailable, isTrue);
      expect(rx.ocrResult!.fields.first.enteredValue, equals('Imatinib'));
      expect(rx.ocrResult!.warnings, contains('Mild glare detected'));

      final listing = AdminListingModel.fromJson({
        'id': 'l-2',
        'donorId': 'd-2',
        'catalogId': 'c-2',
        'catalogCode': 'ONC-01',
        'medicineName': 'Imatinib',
        'handlingClass': 'A',
        'nmraStatus': 'REGISTERED',
        'dosageForm': 'TABLET',
        'quantityTotal': 10,
        'quantityReserved': 0,
        'quantityHandedOver': 0,
        'quantityAvailable': 10,
        'quantityUnit': 'TABLET',
        'listingType': 'DONATE',
        'status': 'PENDING',
        'ocrResult': ocrJson,
      });
      expect(listing.ocrResult, isNotNull);
      expect(listing.ocrResult!.verdict, equals('PASS'));
      expect(listing.ocrResult!.processingTimeMs, equals(1520));
    });
  });
}
