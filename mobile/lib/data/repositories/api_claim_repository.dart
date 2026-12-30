import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../models/claim_request_model.dart';
import 'claim_repository.dart';

/// Remote REST implementation of [ClaimRepository] backed by Spring Boot
/// `/api/v1/patient/claims`, `/api/v1/donor/claims`, and `/api/v1/claims`.
class ApiClaimRepository implements ClaimRepository {
  final Dio _dio;

  ApiClaimRepository({Dio? dio}) : _dio = dio ?? DioClient.instance.dio;

  @override
  Future<List<ClaimRequestModel>> getPatientClaims(String patientId) async {
    try {
      final response = await _dio.get<dynamic>(
        '/patient/claims',
        queryParameters: {'size': 50},
      );
      final list = DioClient.extractList(response.data);
      return list
          .map((e) => ClaimRequestModel.fromJson(e as Map<String, dynamic>))
          .toList();
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<List<ClaimRequestModel>> getDonorClaims(String donorId) async {
    try {
      final response = await _dio.get<dynamic>(
        '/donor/claims',
        queryParameters: {'size': 50},
      );
      final list = DioClient.extractList(response.data);
      return list
          .map((e) => ClaimRequestModel.fromJson(e as Map<String, dynamic>))
          .toList();
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<List<ClaimRequestModel>> getListingClaims(String listingId) async {
    final claims = await getDonorClaims('');
    return claims.where((c) => c.listingId == listingId).toList();
  }

  @override
  Future<ClaimRequestModel> getClaimById(String id) async {
    try {
      final response = await _dio.get<dynamic>('/patient/claims/$id');
      return ClaimRequestModel.fromJson(DioClient.extractMap(response.data));
    } on DioException catch (e) {
      if (e.response?.statusCode == 403 || e.response?.statusCode == 404) {
        try {
          final donorRes = await _dio.get<dynamic>('/donor/claims/$id');
          return ClaimRequestModel.fromJson(DioClient.extractMap(donorRes.data));
        } on DioException catch (donorErr) {
          throw ApiError.fromDioException(donorErr);
        }
      }
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<ClaimRequestModel> submitClaim({
    required String patientId,
    required String listingId,
    String? medicineLabel,
    String? medicineName,
    int quantity = 1,
    String? prescriptionId,
    String? prescriptionItemId,
    String? donorId,
    String? donorLabel,
    bool isUrgent = false,
    String? notes,
  }) async {
    try {
      if (prescriptionItemId == null || prescriptionItemId.isEmpty) {
        throw ApiError(
          statusCode: 400,
          message:
              'An approved prescription item matching this medicine is required before submitting a claim.',
        );
      }

      // Backend CreateClaimRequest strictly accepts only these 3 fields
      final response = await _dio.post<dynamic>(
        '/patient/claims',
        data: {
          'prescriptionItemId': prescriptionItemId,
          'listingId': listingId,
          'quantityRequested': quantity,
        },
      );
      return ClaimRequestModel.fromJson(DioClient.extractMap(response.data));
    } on ApiError {
      rethrow;
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<ClaimRequestModel> updateClaimStatus({
    required String claimId,
    required ClaimStatus status,
    String? notes,
  }) async {
    try {
      Response<dynamic> response;
      if (status == ClaimStatus.cancelled) {
        response = await _dio.post<dynamic>(
          '/patient/claims/$claimId/cancel',
          data: {
            if (notes != null && notes.trim().isNotEmpty) 'reason': notes.trim(),
          },
        );
      } else if (status == ClaimStatus.completed || status == ClaimStatus.handedOver) {
        response = await _dio.post<dynamic>('/claims/$claimId/confirm-handover');
      } else {
        response = await _dio.post<dynamic>(
          '/claims/$claimId/report-issue',
          data: {
            'reason': (notes != null && notes.trim().isNotEmpty)
                ? notes.trim()
                : 'Issue reported by user',
          },
        );
      }
      return ClaimRequestModel.fromJson(DioClient.extractMap(response.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }
}
