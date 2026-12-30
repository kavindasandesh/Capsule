import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../models/admin_prescription_model.dart';
import '../models/paged_result.dart';

/// Admin prescription review & doctor confirmation assignment endpoints.
class ApiAdminPrescriptionsRepository {
  final Dio _dio;

  ApiAdminPrescriptionsRepository({Dio? dio})
      : _dio = dio ?? DioClient.instance.dio;

  Future<PagedResult<AdminPrescriptionModel>> listPrescriptions({
    bool pendingOnly = false,
    String? status,
    int page = 0,
    int size = 20,
  }) async {
    try {
      final path =
          pendingOnly ? '/admin/prescriptions/pending' : '/admin/prescriptions';
      final res = await _dio.get<dynamic>(
        path,
        queryParameters: {
          if (!pendingOnly && status != null && status.isNotEmpty) 'status': status,
          'page': page,
          'size': size,
        },
      );
      return PagedResult.fromJson(res.data, AdminPrescriptionModel.fromJson);
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminPrescriptionModel> getPrescription(String id) async {
    try {
      final res = await _dio.get<dynamic>('/admin/prescriptions/$id');
      return AdminPrescriptionModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminPrescriptionModel> approve(String id) async {
    try {
      final res = await _dio.post<dynamic>('/admin/prescriptions/$id/approve');
      return AdminPrescriptionModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminPrescriptionModel> reject(String id, String reason) async {
    try {
      final res = await _dio.post<dynamic>(
        '/admin/prescriptions/$id/reject',
        data: {'reason': reason.trim()},
      );
      return AdminPrescriptionModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<void> requestDoctorConfirmation({
    required String prescriptionId,
    required String doctorId,
    String? note,
  }) async {
    try {
      await _dio.post<dynamic>(
        '/admin/prescriptions/$prescriptionId/request-doctor-confirmation',
        data: {
          'doctorId': doctorId,
          if (note != null && note.trim().isNotEmpty) 'note': note.trim(),
        },
      );
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }
}
