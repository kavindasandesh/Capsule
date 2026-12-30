import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../models/prescription_model.dart';
import 'api_catalog_repository.dart';
import 'catalog_repository.dart';
import 'prescription_repository.dart';

/// Remote REST implementation of [PrescriptionRepository] backed by Spring Boot
/// `/api/v1/patient/prescriptions` and `/api/v1/doctor/confirmations`.
class ApiPrescriptionRepository implements PrescriptionRepository {
  final Dio _dio;
  final CatalogRepository _catalogRepository;

  ApiPrescriptionRepository({
    Dio? dio,
    CatalogRepository? catalogRepository,
  })  : _dio = dio ?? DioClient.instance.dio,
        _catalogRepository = catalogRepository ?? ApiCatalogRepository(dio: dio);

  @override
  Future<List<PrescriptionModel>> getPatientPrescriptions(String patientId) async {
    try {
      final response = await _dio.get<dynamic>(
        '/patient/prescriptions',
        queryParameters: {'size': 50},
      );
      final list = DioClient.extractList(response.data);
      return list
          .map((e) => PrescriptionModel.fromJson(e as Map<String, dynamic>))
          .toList();
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<List<PrescriptionModel>> getDoctorConfirmationRequests(String doctorId) async {
    try {
      final response = await _dio.get<dynamic>(
        '/doctor/confirmations/pending',
        queryParameters: {'size': 50},
      );
      final list = DioClient.extractList(response.data);
      return list
          .map(
            (e) => PrescriptionModel.fromDoctorConfirmationJson(
              e as Map<String, dynamic>,
            ),
          )
          .toList();
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<List<PrescriptionModel>> getPendingVerifications() async {
    return getDoctorConfirmationRequests('');
  }

  @override
  Future<PrescriptionModel> getPrescriptionById(String id) async {
    try {
      final response = await _dio.get<dynamic>('/patient/prescriptions/$id');
      return PrescriptionModel.fromJson(DioClient.extractMap(response.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<PrescriptionModel> uploadPrescription({
    required String patientId,
    required String patientName,
    required List<String> imageUrls,
    required List<PrescriptionItem> items,
    String? diagnosis,
    UrgencyLevel urgency = UrgencyLevel.normal,
  }) async {
    try {
      // 1. Upload local prescription scans first via POST /api/v1/files (purpose = PRESCRIPTION)
      final fileIds = await DioClient.uploadFiles(
        _dio,
        paths: imageUrls,
        purpose: 'PRESCRIPTION',
      );
      if (fileIds.isEmpty) {
        throw ApiError(
          statusCode: 400,
          message: 'Please attach at least 1 valid prescription photo (JPEG/PNG).',
        );
      }

      // 2. Build strict PrescriptionItemRequest items with catalogId + normalized strength & enums
      final apiItems = <Map<String, dynamic>>[];
      for (final item in items) {
        var catalogId = item.catalogId;
        var isCombination = item.isCombination;
        if (catalogId == null || catalogId.isEmpty) {
          final match = await _catalogRepository.findFirstMatch(item.genericName);
          if (match == null) {
            throw ApiError(
              statusCode: 400,
              message:
                  'Medicine "${item.genericName}" was not found in the CAPSULE approved catalog. Please select a medicine from the catalog list.',
            );
          }
          catalogId = match.id;
          isCombination = match.isCombination;
        }

        final apiDosageForm = DioClient.mapDosageFormToApi(item.dosageForm);
        final apiQuantityUnit = DioClient.defaultQuantityUnitForDosageForm(apiDosageForm);
        final strengthFields = DioClient.buildStrengthPayload(
          item.strength,
          isCombination: isCombination,
        );

        apiItems.add({
          'catalogId': catalogId,
          ...strengthFields,
          'dosageForm': apiDosageForm,
          'quantity': item.quantityNeeded,
          'quantityUnit': apiQuantityUnit,
        });
      }

      // 3. POST clean CreatePrescriptionRequest JSON (strictly no unknown fields!)
      final payload = <String, dynamic>{
        'issuedDate': DioClient.formatDateOnly(DateTime.now()),
        'urgent': urgency == UrgencyLevel.urgent,
        'fileIds': fileIds,
        'items': apiItems,
      };

      final response =
          await _dio.post<dynamic>('/patient/prescriptions', data: payload);
      return PrescriptionModel.fromJson(DioClient.extractMap(response.data));
    } on ApiError {
      rethrow;
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<PrescriptionModel> respondToConfirmation({
    required String prescriptionId,
    required String doctorId,
    required String doctorName,
    required bool isApproved,
    String? notes,
  }) async {
    try {
      final action = isApproved ? 'confirm' : 'reject';
      final response = await _dio.post<dynamic>(
        '/doctor/confirmations/$prescriptionId/$action',
        data: {
          if (notes != null && notes.trim().isNotEmpty) 'note': notes.trim(),
        },
      );
      return PrescriptionModel.fromDoctorConfirmationJson(
        DioClient.extractMap(response.data),
      );
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<PrescriptionModel> verifyPrescription({
    required String prescriptionId,
    required String doctorId,
    required String doctorName,
    required bool isVerified,
    String? notes,
  }) async {
    return respondToConfirmation(
      prescriptionId: prescriptionId,
      doctorId: doctorId,
      doctorName: doctorName,
      isApproved: isVerified,
      notes: notes,
    );
  }
}
