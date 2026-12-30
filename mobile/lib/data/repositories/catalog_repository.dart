import '../models/catalog_medicine_model.dart';

/// Contract for querying the curated NMRA medicine catalog.
abstract class CatalogRepository {
  Future<List<CatalogMedicineModel>> searchMedicines({
    String? query,
    String? category,
    String? dosageForm,
    int size = 100,
  });

  Future<CatalogMedicineModel?> findFirstMatch(String query);
}
