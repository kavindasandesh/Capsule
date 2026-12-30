import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../models/admin_listing_model.dart';
import '../models/paged_result.dart';

/// Admin medicine listing verification & Class D special-risk sign-off endpoints.
class ApiAdminListingsRepository {
  final Dio _dio;

  ApiAdminListingsRepository({Dio? dio}) : _dio = dio ?? DioClient.instance.dio;

  Future<PagedResult<AdminListingModel>> listListings({
    bool pendingOnly = false,
    String? status,
    int page = 0,
    int size = 20,
  }) async {
    try {
      final path = pendingOnly ? '/admin/listings/pending' : '/admin/listings';
      final res = await _dio.get<dynamic>(
        path,
        queryParameters: {
          if (!pendingOnly && status != null && status.isNotEmpty) 'status': status,
          'page': page,
          'size': size,
        },
      );
      return PagedResult.fromJson(res.data, AdminListingModel.fromJson);
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminListingModel> getListing(String id) async {
    try {
      final res = await _dio.get<dynamic>('/admin/listings/$id');
      return AdminListingModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminListingModel> verifySpecialRisk(String id) async {
    try {
      final res =
          await _dio.post<dynamic>('/admin/listings/$id/verify-special-risk');
      return AdminListingModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminListingModel> approve(String id) async {
    try {
      final res = await _dio.post<dynamic>('/admin/listings/$id/approve');
      return AdminListingModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<AdminListingModel> reject(String id, String reason) async {
    try {
      final res = await _dio.post<dynamic>(
        '/admin/listings/$id/reject',
        data: {'reason': reason.trim()},
      );
      return AdminListingModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }
}
