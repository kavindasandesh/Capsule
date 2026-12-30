import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../models/medicine_listing_model.dart';
import 'api_catalog_repository.dart';
import 'catalog_repository.dart';
import 'medicine_repository.dart';

/// Remote REST implementation of [MedicineRepository] backed by Spring Boot
/// `/api/v1/listings`, `/api/v1/donor/listings`, and `/api/v1/patient/prescriptions/.../matches`.
class ApiMedicineRepository implements MedicineRepository {
  final Dio _dio;
  final CatalogRepository _catalogRepository;

  ApiMedicineRepository({
    Dio? dio,
    CatalogRepository? catalogRepository,
  })  : _dio = dio ?? DioClient.instance.dio,
        _catalogRepository = catalogRepository ?? ApiCatalogRepository(dio: dio);

  @override
  Future<List<MedicineListingModel>> getAvailableMedicines({
    String? searchQuery,
    String? district,
    String? dosageForm,
  }) async {
    try {
      final response = await _dio.get<dynamic>(
        '/listings/search',
        queryParameters: {
          if (searchQuery != null && searchQuery.trim().isNotEmpty)
            'q': searchQuery.trim(),
          if (district != null && district.trim().isNotEmpty)
            'district': district.trim(),
          if (dosageForm != null && dosageForm.trim().isNotEmpty)
            'dosageForm': DioClient.mapDosageFormToApi(dosageForm),
          'size': 50,
        },
      );
      final list = DioClient.extractList(response.data);
      return list
          .map((e) => MedicineListingModel.fromJson(e as Map<String, dynamic>))
          .toList();
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<List<MedicineListingModel>> getDonorMedicines(String donorId) async {
    try {
      final response = await _dio.get<dynamic>(
        '/donor/listings',
        queryParameters: {'size': 50},
      );
      final list = DioClient.extractList(response.data);
      return list
          .map((e) => MedicineListingModel.fromJson(e as Map<String, dynamic>))
          .toList();
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<MedicineListingModel> getMedicineById(String id) async {
    try {
      final response = await _dio.get<dynamic>('/listings/$id');
      return MedicineListingModel.fromJson(DioClient.extractMap(response.data));
    } on DioException catch (e) {
      // Donor viewing their own PENDING/REJECTED listing falls back to `/donor/listings/{id}`
      if (e.response?.statusCode == 404 || e.response?.statusCode == 403) {
        try {
          final donorRes = await _dio.get<dynamic>('/donor/listings/$id');
          return MedicineListingModel.fromJson(DioClient.extractMap(donorRes.data));
        } on DioException catch (donorErr) {
          throw ApiError.fromDioException(donorErr);
        }
      }
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<MedicineListingModel> createMedicineListing(MedicineListingModel listing) async {
    try {
      // 1. Resolve catalogId (and combination flag) from backend catalog if not selected yet
      var catalogId = listing.catalogId;
      var isCombination = listing.isCombination;
      if (catalogId == null || catalogId.isEmpty) {
        final match = await _catalogRepository.findFirstMatch(listing.genericName);
        if (match == null) {
          throw ApiError(
            statusCode: 400,
            message:
                'Medicine "${listing.genericName}" was not found in the CAPSULE approved catalog. Please select a medicine from the catalog list.',
          );
        }
        catalogId = match.id;
        isCombination = match.isCombination;
      }

      // 2. Upload local photos first via POST /api/v1/files (purpose = MEDICINE_PHOTO)
      final photoFileIds = await DioClient.uploadFiles(
        _dio,
        paths: listing.imageUrls,
        purpose: 'MEDICINE_PHOTO',
      );
      if (photoFileIds.isEmpty) {
        throw ApiError(
          statusCode: 400,
          message: 'Please attach at least 1 valid medicine photo (JPEG/PNG).',
        );
      }

      // 3. Build strict CreateListingRequest JSON (fail-on-unknown-properties is enabled!)
      final apiDosageForm = DioClient.mapDosageFormToApi(listing.dosageForm);
      final apiQuantityUnit = DioClient.defaultQuantityUnitForDosageForm(apiDosageForm);
      final strengthFields = DioClient.buildStrengthPayload(
        listing.strength,
        isCombination: isCombination,
      );

      final payload = <String, dynamic>{
        'catalogId': catalogId,
        ...strengthFields,
        'dosageForm': apiDosageForm,
        'quantityTotal': listing.quantity,
        'quantityUnit': apiQuantityUnit,
        if (listing.batchNumber.trim().isNotEmpty)
          'batchNumber': listing.batchNumber.trim(),
        'expiryDate': DioClient.formatDateOnly(listing.expiryDate),
        'listingType': listing.offerType.toApi(),
        if (listing.offerType == OfferType.fairPrice)
          'priceNote': listing.priceNote ??
              (listing.price != null ? 'LKR ${listing.price!.toStringAsFixed(0)}' : null),
        'packagingSealed': listing.isSealed && listing.packaging.toLowerCase() != 'opened',
        if (listing.storageNote != null && listing.storageNote!.trim().isNotEmpty)
          'storageNote': listing.storageNote!.trim(),
        'photoFileIds': photoFileIds,
      };
      payload.removeWhere((_, v) => v == null);

      final response = await _dio.post<dynamic>('/donor/listings', data: payload);
      return MedicineListingModel.fromJson(DioClient.extractMap(response.data));
    } on ApiError {
      rethrow;
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<MedicineListingModel> updateMedicineListing(MedicineListingModel listing) async {
    try {
      final apiDosageForm = DioClient.mapDosageFormToApi(listing.dosageForm);
      final strengthFields = DioClient.buildStrengthPayload(
        listing.strength,
        isCombination: listing.isCombination,
      );

      final payload = <String, dynamic>{
        if (listing.offerType == OfferType.fairPrice)
          'priceNote': listing.priceNote ??
              (listing.price != null ? 'LKR ${listing.price!.toStringAsFixed(0)}' : null),
        'packagingSealed': listing.isSealed && listing.packaging.toLowerCase() != 'opened',
        if (listing.storageNote != null && listing.storageNote!.trim().isNotEmpty)
          'storageNote': listing.storageNote!.trim(),
        'expiryDate': DioClient.formatDateOnly(listing.expiryDate),
        if (listing.batchNumber.trim().isNotEmpty)
          'batchNumber': listing.batchNumber.trim(),
        ...strengthFields,
        'dosageForm': apiDosageForm,
        'quantityTotal': listing.quantity,
      };
      payload.removeWhere((_, v) => v == null);

      final response =
          await _dio.put<dynamic>('/donor/listings/${listing.id}', data: payload);
      return MedicineListingModel.fromJson(DioClient.extractMap(response.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<void> deleteMedicineListing(String id) async {
    try {
      await _dio.post<dynamic>('/donor/listings/$id/withdraw');
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<List<MedicineListingModel>> getMatches({
    required String genericName,
    required String strength,
    required String dosageForm,
    String? district,
    int neededQuantity = 1,
    String? prescriptionId,
    String? prescriptionItemId,
  }) async {
    try {
      if (prescriptionId != null &&
          prescriptionId.isNotEmpty &&
          prescriptionItemId != null &&
          prescriptionItemId.isNotEmpty) {
        final response = await _dio.get<dynamic>(
          '/patient/prescriptions/$prescriptionId/items/$prescriptionItemId/matches',
        );
        final list = DioClient.extractList(response.data);
        return list
            .map((e) => MedicineListingModel.fromJson(e as Map<String, dynamic>))
            .toList();
      }

      // Fallback search when called without a persisted prescription item ID
      return await getAvailableMedicines(
        searchQuery: genericName,
        district: district,
        dosageForm: dosageForm,
      );
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }
}
