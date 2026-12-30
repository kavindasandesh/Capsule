/// Represents a curated medicine entry from `GET /api/v1/catalog`.
class CatalogMedicineModel {
  final String id;
  final String code;
  final String genericName;
  final String displayName;
  final String category;
  final String? exampleBrand;
  final String handlingClass; // A, B, C, D
  final String nmraStatus; // REGISTERED, NOT_REGISTERED, UNKNOWN
  final bool isCombination;
  final bool active;
  final List<String> allowedDosageForms; // Backend DosageForm enums (e.g. TABLET)

  const CatalogMedicineModel({
    required this.id,
    required this.code,
    required this.genericName,
    required this.displayName,
    required this.category,
    this.exampleBrand,
    required this.handlingClass,
    required this.nmraStatus,
    this.isCombination = false,
    this.active = true,
    this.allowedDosageForms = const [],
  });

  /// Class C (cold-chain) and NOT_REGISTERED medicines cannot be listed by donors.
  bool get isRestrictedForDonation =>
      handlingClass.toUpperCase() == 'C' ||
      nmraStatus.toUpperCase() == 'NOT_REGISTERED';

  factory CatalogMedicineModel.fromJson(Map<String, dynamic> json) {
    return CatalogMedicineModel(
      id: json['id']?.toString() ?? '',
      code: json['code']?.toString() ?? '',
      genericName: json['genericName']?.toString() ?? '',
      displayName: json['displayName']?.toString() ?? json['genericName']?.toString() ?? '',
      category: json['category']?.toString() ?? '',
      exampleBrand: json['exampleBrand']?.toString(),
      handlingClass: json['handlingClass']?.toString() ?? 'A',
      nmraStatus: json['nmraStatus']?.toString() ?? 'UNKNOWN',
      isCombination: (json['combination'] as bool?) ?? (json['isCombination'] as bool?) ?? false,
      active: json['active'] as bool? ?? true,
      allowedDosageForms: (json['allowedDosageForms'] as List<dynamic>?)
              ?.map((e) => e.toString())
              .toList() ??
          const [],
    );
  }
}
