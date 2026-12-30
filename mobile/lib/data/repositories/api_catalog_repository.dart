import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../models/catalog_medicine_model.dart';
import 'catalog_repository.dart';

/// Remote REST implementation of [CatalogRepository] backed by `GET /api/v1/catalog`.
class ApiCatalogRepository implements CatalogRepository {
  final Dio _dio;
  List<CatalogMedicineModel>? _cachedAll;

  ApiCatalogRepository({Dio? dio}) : _dio = dio ?? DioClient.instance.dio;

  @override
  Future<List<CatalogMedicineModel>> searchMedicines({
    String? query,
    String? category,
    String? dosageForm,
    int size = 100,
  }) async {
    final isUnfiltered = (query == null || query.trim().isEmpty) &&
        (category == null || category.trim().isEmpty) &&
        (dosageForm == null || dosageForm.trim().isEmpty);
    if (isUnfiltered && _cachedAll != null) {
      return _cachedAll!;
    }

    try {
      final response = await _dio.get<dynamic>(
        '/catalog',
        queryParameters: {
          if (query != null && query.trim().isNotEmpty) 'q': query.trim(),
          if (category != null && category.trim().isNotEmpty) 'category': category.trim(),
          if (dosageForm != null && dosageForm.trim().isNotEmpty)
            'dosageForm': DioClient.mapDosageFormToApi(dosageForm),
          'size': size,
        },
      );
      final list = DioClient.extractList(response.data);
      final items = list
          .map((e) => CatalogMedicineModel.fromJson(e as Map<String, dynamic>))
          .toList();
      if (isUnfiltered) {
        _cachedAll = items;
      }
      return items;
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<CatalogMedicineModel?> findFirstMatch(String query) async {
    final trimmed = query.trim();
    if (trimmed.isEmpty) return null;
    final results = await searchMedicines(query: trimmed, size: 20);
    if (results.isEmpty) return null;
    final lower = trimmed.toLowerCase();
    return results.firstWhere(
      (m) =>
          m.genericName.toLowerCase() == lower ||
          m.displayName.toLowerCase() == lower,
      orElse: () => results.first,
    );
  }
}
