import '../models/catalog_medicine_model.dart';
import 'catalog_repository.dart';

/// Mock catalog matching key Sri Lankan medicines used in offline demo mode.
class MockCatalogRepository implements CatalogRepository {
  static const List<CatalogMedicineModel> _seed = [
    CatalogMedicineModel(
      id: 'cat-imatinib',
      code: 'ONC-01',
      genericName: 'Imatinib mesylate',
      displayName: 'Imatinib',
      category: 'Oncology',
      exampleBrand: 'Glivec',
      handlingClass: 'A',
      nmraStatus: 'REGISTERED',
      allowedDosageForms: ['TABLET', 'CAPSULE'],
    ),
    CatalogMedicineModel(
      id: 'cat-rivaroxaban',
      code: 'CVD-04',
      genericName: 'Rivaroxaban',
      displayName: 'Rivaroxaban',
      category: 'Cardiovascular',
      exampleBrand: 'Xarelto',
      handlingClass: 'A',
      nmraStatus: 'REGISTERED',
      allowedDosageForms: ['TABLET'],
    ),
    CatalogMedicineModel(
      id: 'cat-sacubitril',
      code: 'CVD-01',
      genericName: 'Sacubitril/valsartan',
      displayName: 'Sacubitril/valsartan',
      category: 'Cardiovascular',
      exampleBrand: 'Entresto',
      handlingClass: 'A',
      nmraStatus: 'REGISTERED',
      isCombination: true,
      allowedDosageForms: ['TABLET'],
    ),
    CatalogMedicineModel(
      id: 'cat-semaglutide',
      code: 'END-01',
      genericName: 'Semaglutide',
      displayName: 'Semaglutide',
      category: 'Endocrine / diabetes',
      exampleBrand: 'Ozempic',
      handlingClass: 'B',
      nmraStatus: 'REGISTERED',
      allowedDosageForms: ['SC_PEN', 'TABLET'],
    ),
    CatalogMedicineModel(
      id: 'cat-letrozole',
      code: 'ONC-14',
      genericName: 'Letrozole',
      displayName: 'Letrozole',
      category: 'Oncology',
      exampleBrand: 'Femara',
      handlingClass: 'A',
      nmraStatus: 'REGISTERED',
      allowedDosageForms: ['TABLET'],
    ),
  ];

  @override
  Future<List<CatalogMedicineModel>> searchMedicines({
    String? query,
    String? category,
    String? dosageForm,
    int size = 100,
  }) async {
    if (query == null || query.trim().isEmpty) return _seed;
    final lower = query.trim().toLowerCase();
    return _seed
        .where(
          (m) =>
              m.genericName.toLowerCase().contains(lower) ||
              m.displayName.toLowerCase().contains(lower) ||
              (m.exampleBrand?.toLowerCase().contains(lower) ?? false),
        )
        .toList();
  }

  @override
  Future<CatalogMedicineModel?> findFirstMatch(String query) async {
    final results = await searchMedicines(query: query);
    return results.isNotEmpty ? results.first : null;
  }
}
