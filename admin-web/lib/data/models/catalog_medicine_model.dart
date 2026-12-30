/// Maps Spring Boot `MedicineCatalogResponse` and builds strict `MedicineCatalogRequest`.
/// CRITICAL: Lombok serializes/deserializes `isCombination` as `"combination"`.
class CatalogMedicineModel {
  final String id;
  final String code;
  final String genericName;
  final String displayName;
  final String category;
  final String? indicationGroup;
  final String? drugClass;
  final String? exampleBrand;
  final String? formDescription;
  final String handlingClass; // A, B, C, D
  final String nmraStatus; // REGISTERED, NOT_REGISTERED, UNKNOWN
  final bool combination;
  final bool active;
  final List<String> allowedDosageForms;

  const CatalogMedicineModel({
    required this.id,
    required this.code,
    required this.genericName,
    required this.displayName,
    required this.category,
    this.indicationGroup,
    this.drugClass,
    this.exampleBrand,
    this.formDescription,
    required this.handlingClass,
    required this.nmraStatus,
    this.combination = false,
    this.active = true,
    this.allowedDosageForms = const [],
  });

  factory CatalogMedicineModel.fromJson(Map<String, dynamic> json) {
    return CatalogMedicineModel(
      id: json['id']?.toString() ?? '',
      code: json['code']?.toString() ?? '',
      genericName: json['genericName']?.toString() ?? '',
      displayName: json['displayName']?.toString() ?? '',
      category: json['category']?.toString() ?? '',
      indicationGroup: json['indicationGroup']?.toString(),
      drugClass: json['drugClass']?.toString(),
      exampleBrand: json['exampleBrand']?.toString(),
      formDescription: json['formDescription']?.toString(),
      handlingClass: json['handlingClass']?.toString() ?? 'A',
      nmraStatus: json['nmraStatus']?.toString() ?? 'UNKNOWN',
      combination:
          (json['combination'] as bool?) ?? (json['isCombination'] as bool?) ?? false,
      active: json['active'] as bool? ?? true,
      allowedDosageForms:
          (json['allowedDosageForms'] as List<dynamic>? ?? const [])
              .map((e) => e.toString())
              .toList(),
    );
  }

  /// Strict `MedicineCatalogRequest` payload (`fail-on-unknown-properties: true`).
  Map<String, dynamic> toRequestJson() {
    return {
      'code': code.trim(),
      'genericName': genericName.trim(),
      'displayName': displayName.trim(),
      'category': category.trim(),
      if (indicationGroup != null && indicationGroup!.trim().isNotEmpty)
        'indicationGroup': indicationGroup!.trim(),
      if (drugClass != null && drugClass!.trim().isNotEmpty)
        'drugClass': drugClass!.trim(),
      if (exampleBrand != null && exampleBrand!.trim().isNotEmpty)
        'exampleBrand': exampleBrand!.trim(),
      if (formDescription != null && formDescription!.trim().isNotEmpty)
        'formDescription': formDescription!.trim(),
      'handlingClass': handlingClass.trim().toUpperCase(),
      'nmraStatus': nmraStatus.trim().toUpperCase(),
      'combination': combination,
      'allowedDosageForms': allowedDosageForms,
    };
  }
}
