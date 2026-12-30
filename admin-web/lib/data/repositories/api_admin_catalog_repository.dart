import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../models/catalog_medicine_model.dart';
import '../models/paged_result.dart';

/// Medicine catalog search (`GET /catalog`) & admin CRUD (`/admin/catalog`).
class ApiAdminCatalogRepository {
  final Dio _dio;

  ApiAdminCatalogRepository({Dio? dio}) : _dio = dio ?? DioClient.instance.dio;

  Future<PagedResult<CatalogMedicineModel>> listCatalog({
    String? query,
    String? category,
    String? handlingClass,
    String? dosageForm,
    bool? active,
    int page = 0,
    int size = 20,
  }) async {
    try {
      final res = await _dio.get<dynamic>(
        '/admin/catalog',
        queryParameters: {
          if (query != null && query.trim().isNotEmpty) 'q': query.trim(),
          if (category != null && category.trim().isNotEmpty)
            'category': category.trim(),
          if (handlingClass != null && handlingClass.trim().isNotEmpty)
            'handlingClass': handlingClass.trim(),
          if (active != null) 'active': active,
          'page': page,
          'size': size,
        },
      );
      return PagedResult.fromJson(res.data, CatalogMedicineModel.fromJson);
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<CatalogMedicineModel> create(CatalogMedicineModel item) async {
    try {
      final res = await _dio.post<dynamic>(
        '/admin/catalog',
        data: item.toRequestJson(),
      );
      return CatalogMedicineModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<CatalogMedicineModel> update(String id, CatalogMedicineModel item) async {
    try {
      final res = await _dio.put<dynamic>(
        '/admin/catalog/$id',
        data: item.toRequestJson(),
      );
      return CatalogMedicineModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Future<CatalogMedicineModel> setActive(String id, bool active) async {
    try {
      final res = await _dio.patch<dynamic>(
        '/admin/catalog/$id/active',
        data: {'active': active},
      );
      return CatalogMedicineModel.fromJson(DioClient.extractMap(res.data));
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }
}
